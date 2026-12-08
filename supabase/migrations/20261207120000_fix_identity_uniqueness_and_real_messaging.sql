-- ==============================================================================
-- Migration: 20261207120000_fix_identity_uniqueness_and_real_messaging.sql
--
-- Fixes two critical architectural flaws:
-- 1. Account & Email Uniqueness:
--    - Backfills blank university_email from auth.users and normalizes emails.
--    - Enforces case-insensitive normalized uniqueness + non-null/non-empty checks.
--    - Replaces handle_new_auth_user() (removing EXCEPTION WHEN OTHERS swallowing)
--      so duplicate signups across auth.users / campusprofile roll back atomically.
--    - Adds check_email_registered(TEXT) RPC checking both auth.users and
--      campusprofile case-insensitively.
--    - Drops leftover wide-open campusprofile write policies.
--
-- 2. Real Messaging Architecture:
--    - Normalizes 1:1 conversations and participants (campus_dm_conversations,
--      campus_dm_participants) with participant-scoped RLS.
--    - Drops leaked "Public can view chat messages" / wide-open policies on
--      campus_chat_messages.
--    - Fixes delivery/read state machine (server defaults is_delivered=false,
--      adds recipient-safe SECURITY DEFINER RPCs for delivered/read receipts & reactions).
--    - Adds newest-first composite pagination indexes, idempotent BEFORE INSERT
--      triggers with 60 msgs/min sliding-window rate limiting, max length checks,
--      and opportunistic stale typing cleanup.
--    - Ensures Realtime publications for DM conversations and typing tables.
-- ==============================================================================

-- ------------------------------------------------------------------------------
-- PART 1: STRICT ACCOUNT & EMAIL UNIQUENESS
-- ------------------------------------------------------------------------------

-- 1a. Backfill blank university_email from auth.users where safe (no conflict)
UPDATE public.campusprofile AS p
SET university_email = LOWER(BTRIM(u.email))
FROM auth.users AS u
WHERE p.user_id = u.id
  AND BTRIM(COALESCE(p.university_email, '')) = ''
  AND BTRIM(COALESCE(u.email, '')) <> ''
  AND NOT EXISTS (
      SELECT 1
      FROM public.campusprofile AS other
      WHERE other.id <> p.id
        AND LOWER(BTRIM(other.university_email)) = LOWER(BTRIM(u.email))
  );

-- 1b. Normalize existing non-blank university_email values to lowercase trimmed
UPDATE public.campusprofile AS p
SET university_email = LOWER(BTRIM(p.university_email))
WHERE BTRIM(COALESCE(p.university_email, '')) <> ''
  AND p.university_email <> LOWER(BTRIM(p.university_email))
  AND NOT EXISTS (
      SELECT 1
      FROM public.campusprofile AS other
      WHERE other.id <> p.id
        AND LOWER(BTRIM(other.university_email)) = LOWER(BTRIM(p.university_email))
  );

-- 1c. Keep one authoritative case-insensitive unique index on non-blank email
DROP INDEX IF EXISTS public.idx_campusprofile_unique_email;
CREATE UNIQUE INDEX IF NOT EXISTS idx_campusprofile_unique_normalized_email
    ON public.campusprofile (LOWER(TRIM(university_email)))
    WHERE TRIM(university_email) <> '';

-- 1d. Enforce non-empty email and non-null user_id for all future writes
ALTER TABLE public.campusprofile
    DROP CONSTRAINT IF EXISTS campusprofile_email_non_empty_check;
ALTER TABLE public.campusprofile
    ADD CONSTRAINT campusprofile_email_non_empty_check
    CHECK (BTRIM(university_email) <> '' AND POSITION('@' IN university_email) > 1)
    NOT VALID;

ALTER TABLE public.campusprofile
    DROP CONSTRAINT IF EXISTS campusprofile_user_id_not_null_check;
ALTER TABLE public.campusprofile
    ADD CONSTRAINT campusprofile_user_id_not_null_check
    CHECK (user_id IS NOT NULL)
    NOT VALID;

-- 1e. Before INSERT/UPDATE trigger: normalize email, backfill from auth.users on
-- client upserts that omit university_email, and reject duplicates atomically.
CREATE OR REPLACE FUNCTION public.normalize_and_validate_campusprofile_email()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_auth_email TEXT;
BEGIN
    IF NEW.user_id IS NULL THEN
        RAISE EXCEPTION 'A valid authenticated user_id is required'
            USING ERRCODE = '23502';
    END IF;

    NEW.university_email := LOWER(BTRIM(COALESCE(NEW.university_email, '')));

    IF NEW.university_email = '' THEN
        SELECT LOWER(BTRIM(COALESCE(u.email, '')))
        INTO v_auth_email
        FROM auth.users AS u
        WHERE u.id = NEW.user_id;

        IF v_auth_email IS NOT NULL AND v_auth_email <> '' THEN
            NEW.university_email := v_auth_email;
        END IF;
    END IF;

    IF NEW.university_email = '' OR POSITION('@' IN NEW.university_email) <= 1 THEN
        RAISE EXCEPTION 'A valid email address is required'
            USING ERRCODE = '23514';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM public.campusprofile AS other
        WHERE other.id IS DISTINCT FROM NEW.id
          AND LOWER(BTRIM(other.university_email)) = NEW.university_email
    ) THEN
        RAISE EXCEPTION 'An account with this email already exists'
            USING ERRCODE = '23505';
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS a_normalize_and_validate_campusprofile_email ON public.campusprofile;
CREATE TRIGGER a_normalize_and_validate_campusprofile_email
    BEFORE INSERT OR UPDATE ON public.campusprofile
    FOR EACH ROW
    EXECUTE FUNCTION public.normalize_and_validate_campusprofile_email();

-- 1f. Replace broken handle_new_auth_user(): NEVER swallow errors with WHEN OTHERS.
-- Ensures duplicate emails across auth.users OR campusprofile fail the signup transaction.
CREATE OR REPLACE FUNCTION public.handle_new_auth_user()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    clean_email TEXT := LOWER(BTRIM(COALESCE(NEW.email, '')));
    clean_name TEXT;
    clean_avatar TEXT;
BEGIN
    IF clean_email = '' OR POSITION('@' IN clean_email) <= 1 THEN
        RAISE EXCEPTION 'Email is required to create a campus profile'
            USING ERRCODE = '22023';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM auth.users AS u
        WHERE u.id <> NEW.id
          AND u.deleted_at IS NULL
          AND LOWER(BTRIM(COALESCE(u.email, ''))) = clean_email
    ) THEN
        RAISE EXCEPTION 'An account with this email already exists'
            USING ERRCODE = '23505';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM public.campusprofile AS p
        WHERE p.user_id IS DISTINCT FROM NEW.id
          AND LOWER(BTRIM(COALESCE(p.university_email, ''))) = clean_email
    ) THEN
        RAISE EXCEPTION 'An account with this email already exists'
            USING ERRCODE = '23505';
    END IF;

    clean_name := COALESCE(
        NULLIF(BTRIM(NEW.raw_user_meta_data ->> 'full_name'), ''),
        NULLIF(BTRIM(NEW.raw_user_meta_data ->> 'name'), '')
    );

    IF clean_name IS NULL OR NOT public.is_real_campusprofile_name(clean_name) THEN
        clean_name := INITCAP(BTRIM(REGEXP_REPLACE(SPLIT_PART(clean_email, '@', 1), '[._+-]+', ' ', 'g')));
    END IF;

    IF clean_name IS NULL OR NOT public.is_real_campusprofile_name(clean_name) THEN
        clean_name := 'Patriarch Member';
    END IF;

    clean_avatar := COALESCE(
        NULLIF(BTRIM(NEW.raw_user_meta_data ->> 'avatar_url'), ''),
        NULLIF(BTRIM(NEW.raw_user_meta_data ->> 'picture'), '')
    );

    INSERT INTO public.campusprofile (
        user_id,
        student_id,
        full_name,
        university_email,
        avatar_url,
        is_verified_student,
        campus_merit_points,
        behavioral_trust_score
    )
    VALUES (
        NEW.id,
        'STD-' || UPPER(SUBSTRING(REPLACE(NEW.id::TEXT, '-', '') FROM 1 FOR 12)),
        clean_name,
        clean_email,
        clean_avatar,
        COALESCE(clean_email LIKE '%.edu' OR clean_email LIKE '%.ac.%', false),
        100,
        50
    )
    ON CONFLICT (user_id) DO UPDATE
    SET university_email = EXCLUDED.university_email,
        full_name = COALESCE(NULLIF(BTRIM(public.campusprofile.full_name), ''), EXCLUDED.full_name),
        avatar_url = COALESCE(public.campusprofile.avatar_url, EXCLUDED.avatar_url);

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS on_auth_user_created ON auth.users;
CREATE TRIGGER on_auth_user_created
    AFTER INSERT ON auth.users
    FOR EACH ROW
    EXECUTE FUNCTION public.handle_new_auth_user();

-- 1g. Safe boolean email lookup RPC checking both auth.users and campusprofile
CREATE OR REPLACE FUNCTION public.check_email_registered(p_email TEXT)
RETURNS BOOLEAN
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_email TEXT := LOWER(BTRIM(COALESCE(p_email, '')));
BEGIN
    IF v_email = '' THEN
        RETURN FALSE;
    END IF;

    RETURN EXISTS (
        SELECT 1
        FROM auth.users AS u
        WHERE u.deleted_at IS NULL
          AND LOWER(BTRIM(COALESCE(u.email, ''))) = v_email
    ) OR EXISTS (
        SELECT 1
        FROM public.campusprofile AS p
        WHERE LOWER(BTRIM(COALESCE(p.university_email, ''))) = v_email
    );
END;
$$;

REVOKE ALL ON FUNCTION public.check_email_registered(TEXT) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.check_email_registered(TEXT) TO anon, authenticated;

-- 1h. Drop leftover wide-open campusprofile write policies still present on remote
DROP POLICY IF EXISTS "Allow profile creation on registration" ON public.campusprofile;
DROP POLICY IF EXISTS "Allow profile update for owners" ON public.campusprofile;

DROP POLICY IF EXISTS "Users can insert their own campus profile" ON public.campusprofile;
CREATE POLICY "Users can insert their own campus profile"
    ON public.campusprofile FOR INSERT
    TO authenticated
    WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS "Owner profile edits" ON public.campusprofile;
CREATE POLICY "Owner profile edits"
    ON public.campusprofile FOR UPDATE
    TO authenticated
    USING (auth.uid() = user_id)
    WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS "Owner profile deletion" ON public.campusprofile;
CREATE POLICY "Owner profile deletion"
    ON public.campusprofile FOR DELETE
    TO authenticated
    USING (auth.uid() = user_id);

-- ------------------------------------------------------------------------------
-- PART 2: REAL MESSAGING ARCHITECTURE, PARTICIPANTS, RECEIPTS & RATE LIMITS
-- ------------------------------------------------------------------------------

-- 2a. Normalized DM conversations & participants tables
CREATE TABLE IF NOT EXISTS public.campus_dm_conversations (
    id TEXT PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    last_message_at_ms BIGINT NOT NULL DEFAULT 0,
    last_message_preview TEXT NOT NULL DEFAULT '',
    last_sender_id TEXT NOT NULL DEFAULT ''
);

CREATE TABLE IF NOT EXISTS public.campus_dm_participants (
    conversation_id TEXT NOT NULL REFERENCES public.campus_dm_conversations(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    stable_user_id TEXT NOT NULL DEFAULT '',
    last_delivered_at_ms BIGINT NOT NULL DEFAULT 0,
    last_read_at_ms BIGINT NOT NULL DEFAULT 0,
    joined_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    PRIMARY KEY (conversation_id, user_id)
);

CREATE INDEX IF NOT EXISTS idx_campus_dm_participants_user_conv
    ON public.campus_dm_participants(user_id, conversation_id);

CREATE INDEX IF NOT EXISTS idx_campus_dm_conversations_last_msg
    ON public.campus_dm_conversations(last_message_at_ms DESC);

-- Backfill existing DM channels into campus_dm_conversations
INSERT INTO public.campus_dm_conversations (
    id,
    last_message_at_ms,
    last_message_preview,
    last_sender_id
)
SELECT
    m.channel_id,
    MAX(m.timestamp_epoch_ms),
    COALESCE(
        (
            SELECT LEFT(
                NULLIF(BTRIM(latest.text), ''),
                160
            )
            FROM public.campus_chat_messages AS latest
            WHERE latest.channel_id = m.channel_id
            ORDER BY latest.timestamp_epoch_ms DESC
            LIMIT 1
        ),
        ''
    ),
    COALESCE(
        (
            SELECT latest.sender_id
            FROM public.campus_chat_messages AS latest
            WHERE latest.channel_id = m.channel_id
            ORDER BY latest.timestamp_epoch_ms DESC
            LIMIT 1
        ),
        ''
    )
FROM public.campus_chat_messages AS m
WHERE BTRIM(COALESCE(m.channel_id, '')) <> ''
GROUP BY m.channel_id
ON CONFLICT (id) DO NOTHING;

-- Backfill sender participants
INSERT INTO public.campus_dm_participants (
    conversation_id,
    user_id,
    stable_user_id
)
SELECT DISTINCT
    m.channel_id,
    p.user_id,
    COALESCE(NULLIF(BTRIM(p.student_id), ''), LOWER(BTRIM(p.university_email)), p.user_id::text)
FROM public.campus_chat_messages AS m
JOIN public.campusprofile AS p
  ON p.user_id IS NOT NULL
 AND LOWER(BTRIM(m.sender_id)) IN (
      LOWER(p.user_id::text),
      LOWER(NULLIF(BTRIM(p.student_id), '')),
      LOWER(NULLIF(BTRIM(p.university_email), ''))
 )
WHERE BTRIM(COALESCE(m.channel_id, '')) <> ''
ON CONFLICT (conversation_id, user_id) DO NOTHING;

-- Backfill peer participants derivable from canonical dm_{a}_{b} channel_ids
INSERT INTO public.campus_dm_participants (
    conversation_id,
    user_id,
    stable_user_id
)
SELECT DISTINCT
    c.id,
    p.user_id,
    COALESCE(NULLIF(BTRIM(p.student_id), ''), LOWER(BTRIM(p.university_email)), p.user_id::text)
FROM public.campus_dm_conversations AS c
JOIN public.campusprofile AS p
  ON p.user_id IS NOT NULL
 AND LOWER(c.id) LIKE 'dm_%'
 AND (
      (NULLIF(BTRIM(p.student_id), '') IS NOT NULL AND (
          LOWER(c.id) LIKE 'dm_' || LOWER(BTRIM(p.student_id)) || '_%'
          OR LOWER(c.id) LIKE '%_' || LOWER(BTRIM(p.student_id))
      ))
      OR (NULLIF(BTRIM(p.university_email), '') IS NOT NULL AND (
          LOWER(c.id) LIKE 'dm_' || LOWER(BTRIM(p.university_email)) || '_%'
          OR LOWER(c.id) LIKE '%_' || LOWER(BTRIM(p.university_email))
      ))
      OR LOWER(c.id) LIKE 'dm_' || LOWER(p.user_id::text) || '_%'
      OR LOWER(c.id) LIKE '%_' || LOWER(p.user_id::text)
 )
ON CONFLICT (conversation_id, user_id) DO NOTHING;

ALTER TABLE public.campus_dm_conversations ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.campus_dm_participants ENABLE ROW LEVEL SECURITY;

-- 2b. Helper checking strict DM membership (explicit participant row OR canonical dm_ fallback)
CREATE OR REPLACE FUNCTION public.is_dm_channel_participant(p_channel_id TEXT)
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
    SELECT auth.uid() IS NOT NULL AND (
        EXISTS (
            SELECT 1
            FROM public.campus_dm_participants AS dp
            WHERE dp.conversation_id = p_channel_id
              AND dp.user_id = auth.uid()
        )
        OR EXISTS (
            SELECT 1
            FROM public.campusprofile AS p
            WHERE p.user_id = auth.uid()
              AND LOWER(COALESCE(p_channel_id, '')) LIKE 'dm_%'
              AND (
                  (NULLIF(BTRIM(p.student_id), '') IS NOT NULL AND (
                      LOWER(p_channel_id) LIKE 'dm_' || LOWER(BTRIM(p.student_id)) || '_%'
                      OR LOWER(p_channel_id) LIKE '%_' || LOWER(BTRIM(p.student_id))
                  ))
                  OR (NULLIF(BTRIM(p.university_email), '') IS NOT NULL AND (
                      LOWER(p_channel_id) LIKE 'dm_' || LOWER(BTRIM(p.university_email)) || '_%'
                      OR LOWER(p_channel_id) LIKE '%_' || LOWER(BTRIM(p.university_email))
                  ))
                  OR LOWER(p_channel_id) LIKE 'dm_' || LOWER(p.user_id::text) || '_%'
                  OR LOWER(p_channel_id) LIKE '%_' || LOWER(p.user_id::text)
              )
        )
    );
$$;

REVOKE ALL ON FUNCTION public.is_dm_channel_participant(TEXT) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.is_dm_channel_participant(TEXT) TO authenticated;

-- RLS policies for conversations & participants
DROP POLICY IF EXISTS "Participants read conversations" ON public.campus_dm_conversations;
CREATE POLICY "Participants read conversations"
    ON public.campus_dm_conversations FOR SELECT
    TO authenticated
    USING (public.is_dm_channel_participant(id));

DROP POLICY IF EXISTS "Authenticated users create conversations" ON public.campus_dm_conversations;
CREATE POLICY "Authenticated users create conversations"
    ON public.campus_dm_conversations FOR INSERT
    TO authenticated
    WITH CHECK (BTRIM(COALESCE(id, '')) <> '');

DROP POLICY IF EXISTS "Participants update conversations" ON public.campus_dm_conversations;
CREATE POLICY "Participants update conversations"
    ON public.campus_dm_conversations FOR UPDATE
    TO authenticated
    USING (public.is_dm_channel_participant(id))
    WITH CHECK (public.is_dm_channel_participant(id));

DROP POLICY IF EXISTS "Participants read memberships" ON public.campus_dm_participants;
CREATE POLICY "Participants read memberships"
    ON public.campus_dm_participants FOR SELECT
    TO authenticated
    USING (user_id = auth.uid() OR public.is_dm_channel_participant(conversation_id));

DROP POLICY IF EXISTS "Users join own dm conversation" ON public.campus_dm_participants;
CREATE POLICY "Users join own dm conversation"
    ON public.campus_dm_participants FOR INSERT
    TO authenticated
    WITH CHECK (user_id = auth.uid());

DROP POLICY IF EXISTS "Users update own dm cursor" ON public.campus_dm_participants;
CREATE POLICY "Users update own dm cursor"
    ON public.campus_dm_participants FOR UPDATE
    TO authenticated
    USING (user_id = auth.uid())
    WITH CHECK (user_id = auth.uid());

-- 2c. Upgrade campus_chat_messages & campus_server_channel_messages schemas & indexes
ALTER TABLE public.campus_chat_messages
    ALTER COLUMN is_delivered SET DEFAULT false;

ALTER TABLE public.campus_chat_messages
    ADD COLUMN IF NOT EXISTS delivered_at_ms BIGINT DEFAULT NULL,
    ADD COLUMN IF NOT EXISTS read_at_ms BIGINT DEFAULT NULL,
    ADD COLUMN IF NOT EXISTS server_created_at_ms BIGINT NOT NULL DEFAULT ((extract(epoch from timezone('utc'::text, now())) * 1000)::bigint);

ALTER TABLE public.campus_chat_messages
    DROP CONSTRAINT IF EXISTS campus_chat_messages_text_length_check;
ALTER TABLE public.campus_chat_messages
    ADD CONSTRAINT campus_chat_messages_text_length_check
    CHECK (char_length(text) <= 4000)
    NOT VALID;

CREATE INDEX IF NOT EXISTS idx_campus_chat_messages_channel_ts_desc
    ON public.campus_chat_messages(channel_id, timestamp_epoch_ms DESC, id);

CREATE INDEX IF NOT EXISTS idx_campus_chat_messages_sender_ts_desc
    ON public.campus_chat_messages(sender_id, server_created_at_ms DESC);

CREATE INDEX IF NOT EXISTS idx_server_channel_msgs_channel_ts_desc
    ON public.campus_server_channel_messages(channel_id, timestamp_epoch_ms DESC, id);

ALTER TABLE public.campus_server_channel_messages
    DROP CONSTRAINT IF EXISTS campus_server_channel_messages_text_length_check;
ALTER TABLE public.campus_server_channel_messages
    ADD CONSTRAINT campus_server_channel_messages_text_length_check
    CHECK (char_length(text) <= 4000)
    NOT VALID;

-- 2d. Remove leaked public/anon permissive policies on campus_chat_messages
DROP POLICY IF EXISTS "Public can view chat messages" ON public.campus_chat_messages;
DROP POLICY IF EXISTS "Users can insert chat messages" ON public.campus_chat_messages;
DROP POLICY IF EXISTS "Users can update chat messages" ON public.campus_chat_messages;
DROP POLICY IF EXISTS "Users can delete chat messages" ON public.campus_chat_messages;

DROP POLICY IF EXISTS "Participants read direct messages" ON public.campus_chat_messages;
CREATE POLICY "Participants read direct messages"
    ON public.campus_chat_messages FOR SELECT
    TO authenticated
    USING (
        public.is_current_campus_user(sender_id)
        OR public.is_dm_channel_participant(channel_id)
    );

DROP POLICY IF EXISTS "Send own direct messages" ON public.campus_chat_messages;
CREATE POLICY "Send own direct messages"
    ON public.campus_chat_messages FOR INSERT
    TO authenticated
    WITH CHECK (public.is_current_campus_user(sender_id));

DROP POLICY IF EXISTS "Edit own direct messages" ON public.campus_chat_messages;
CREATE POLICY "Edit own direct messages"
    ON public.campus_chat_messages FOR UPDATE
    TO authenticated
    USING (public.is_current_campus_user(sender_id))
    WITH CHECK (public.is_current_campus_user(sender_id));

DROP POLICY IF EXISTS "Delete own direct messages" ON public.campus_chat_messages;
CREATE POLICY "Delete own direct messages"
    ON public.campus_chat_messages FOR DELETE
    TO authenticated
    USING (public.is_current_campus_user(sender_id));

-- 2e. BEFORE INSERT triggers for idempotency, sliding-window rate limits,
-- server delivery defaults, normalized conversation upkeep & typing cleanup
CREATE OR REPLACE FUNCTION public.handle_dm_message_insert()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    now_ms BIGINT := (extract(epoch from timezone('utc'::text, now())) * 1000)::bigint;
    recent_count INTEGER;
    preview TEXT;
BEGIN
    IF char_length(COALESCE(NEW.text, '')) > 4000 THEN
        RAISE EXCEPTION 'Message text exceeds maximum allowed length of 4000 characters'
            USING ERRCODE = '22001';
    END IF;

    -- Idempotent retries of the same message ID must not consume rate-limit budget
    -- or reset server delivery/read receipts.
    IF EXISTS (SELECT 1 FROM public.campus_chat_messages AS existing WHERE existing.id = NEW.id) THEN
        RETURN NEW;
    END IF;

    SELECT COUNT(*)
    INTO recent_count
    FROM public.campus_chat_messages AS m
    WHERE LOWER(BTRIM(m.sender_id)) = LOWER(BTRIM(NEW.sender_id))
      AND m.server_created_at_ms >= (now_ms - 60000);

    IF recent_count >= 60 THEN
        RAISE EXCEPTION 'Rate limit exceeded: please slow down before sending more messages'
            USING ERRCODE = 'P0001';
    END IF;

    NEW.server_created_at_ms := now_ms;
    NEW.is_delivered := false;
    NEW.is_read := false;
    NEW.delivered_at_ms := NULL;
    NEW.read_at_ms := NULL;

    preview := COALESCE(
        NULLIF(LEFT(BTRIM(COALESCE(NEW.text, '')), 160), ''),
        CASE
            WHEN NULLIF(BTRIM(COALESCE(NEW.gif_url, '')), '') IS NOT NULL THEN '[GIF]'
            WHEN NULLIF(BTRIM(COALESCE(NEW.image_url, '')), '') IS NOT NULL THEN '[Photo]'
            ELSE 'Message'
        END
    );

    INSERT INTO public.campus_dm_conversations (
        id,
        last_message_at_ms,
        last_message_preview,
        last_sender_id
    )
    VALUES (
        NEW.channel_id,
        GREATEST(COALESCE(NEW.timestamp_epoch_ms, now_ms), 0),
        preview,
        NEW.sender_id
    )
    ON CONFLICT (id) DO UPDATE
    SET last_message_at_ms = GREATEST(public.campus_dm_conversations.last_message_at_ms, EXCLUDED.last_message_at_ms),
        last_message_preview = CASE
            WHEN EXCLUDED.last_message_at_ms >= public.campus_dm_conversations.last_message_at_ms
            THEN EXCLUDED.last_message_preview
            ELSE public.campus_dm_conversations.last_message_preview
        END,
        last_sender_id = CASE
            WHEN EXCLUDED.last_message_at_ms >= public.campus_dm_conversations.last_message_at_ms
            THEN EXCLUDED.last_sender_id
            ELSE public.campus_dm_conversations.last_sender_id
        END;

    -- Ensure sender and canonical dm_ peer are indexed in campus_dm_participants
    INSERT INTO public.campus_dm_participants (
        conversation_id,
        user_id,
        stable_user_id
    )
    SELECT
        NEW.channel_id,
        p.user_id,
        COALESCE(NULLIF(BTRIM(p.student_id), ''), LOWER(BTRIM(p.university_email)), p.user_id::text)
    FROM public.campusprofile AS p
    WHERE p.user_id IS NOT NULL
      AND (
          LOWER(BTRIM(NEW.sender_id)) IN (
              LOWER(p.user_id::text),
              LOWER(NULLIF(BTRIM(p.student_id), '')),
              LOWER(NULLIF(BTRIM(p.university_email), ''))
          )
          OR (
              LOWER(NEW.channel_id) LIKE 'dm_%' AND (
                  (NULLIF(BTRIM(p.student_id), '') IS NOT NULL AND (
                      LOWER(NEW.channel_id) LIKE 'dm_' || LOWER(BTRIM(p.student_id)) || '_%'
                      OR LOWER(NEW.channel_id) LIKE '%_' || LOWER(BTRIM(p.student_id))
                  ))
                  OR (NULLIF(BTRIM(p.university_email), '') IS NOT NULL AND (
                      LOWER(NEW.channel_id) LIKE 'dm_' || LOWER(BTRIM(p.university_email)) || '_%'
                      OR LOWER(NEW.channel_id) LIKE '%_' || LOWER(BTRIM(p.university_email))
                  ))
                  OR LOWER(NEW.channel_id) LIKE 'dm_' || LOWER(p.user_id::text) || '_%'
                  OR LOWER(NEW.channel_id) LIKE '%_' || LOWER(p.user_id::text)
              )
          )
      )
    ON CONFLICT (conversation_id, user_id) DO NOTHING;

    -- Opportunistic cleanup of stale ephemeral DM typing indicators (>30s)
    DELETE FROM public.campus_dm_typing
    WHERE updated_at_epoch_ms < (now_ms - 30000);

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_handle_dm_message_insert ON public.campus_chat_messages;
CREATE TRIGGER trg_handle_dm_message_insert
    BEFORE INSERT ON public.campus_chat_messages
    FOR EACH ROW
    EXECUTE FUNCTION public.handle_dm_message_insert();

CREATE OR REPLACE FUNCTION public.handle_channel_message_insert()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    now_ms BIGINT := (extract(epoch from timezone('utc'::text, now())) * 1000)::bigint;
    recent_count INTEGER;
BEGIN
    IF char_length(COALESCE(NEW.text, '')) > 4000 THEN
        RAISE EXCEPTION 'Message text exceeds maximum allowed length of 4000 characters'
            USING ERRCODE = '22001';
    END IF;

    IF EXISTS (SELECT 1 FROM public.campus_server_channel_messages AS existing WHERE existing.id = NEW.id) THEN
        RETURN NEW;
    END IF;

    SELECT COUNT(*)
    INTO recent_count
    FROM public.campus_server_channel_messages AS m
    WHERE LOWER(BTRIM(m.sender_id)) = LOWER(BTRIM(NEW.sender_id))
      AND m.timestamp_epoch_ms >= (now_ms - 60000);

    IF recent_count >= 60 THEN
        RAISE EXCEPTION 'Rate limit exceeded: please slow down before sending more messages'
            USING ERRCODE = 'P0001';
    END IF;

    -- Opportunistic cleanup of stale ephemeral channel typing indicators (>30s)
    DELETE FROM public.campus_channel_typing
    WHERE updated_at_epoch_ms < (now_ms - 30000);

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_handle_channel_message_insert ON public.campus_server_channel_messages;
CREATE TRIGGER trg_handle_channel_message_insert
    BEFORE INSERT ON public.campus_server_channel_messages
    FOR EACH ROW
    EXECUTE FUNCTION public.handle_channel_message_insert();

-- 2f. Recipient-safe SECURITY DEFINER RPCs for true delivery/read receipts & reactions
CREATE OR REPLACE FUNCTION public.mark_dm_messages_delivered(p_channel_id TEXT)
RETURNS INTEGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_now_ms BIGINT := (extract(epoch from timezone('utc'::text, now())) * 1000)::bigint;
    v_updated INTEGER := 0;
BEGIN
    IF v_uid IS NULL OR NOT public.is_dm_channel_participant(p_channel_id) THEN
        RETURN 0;
    END IF;

    UPDATE public.campus_chat_messages
    SET is_delivered = true,
        delivered_at_ms = COALESCE(delivered_at_ms, v_now_ms)
    WHERE channel_id = p_channel_id
      AND NOT public.is_current_campus_user(sender_id)
      AND is_delivered = false;

    GET DIAGNOSTICS v_updated = ROW_COUNT;

    UPDATE public.campus_dm_participants
    SET last_delivered_at_ms = GREATEST(last_delivered_at_ms, v_now_ms)
    WHERE conversation_id = p_channel_id
      AND user_id = v_uid;

    RETURN v_updated;
END;
$$;

REVOKE ALL ON FUNCTION public.mark_dm_messages_delivered(TEXT) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.mark_dm_messages_delivered(TEXT) TO authenticated;

CREATE OR REPLACE FUNCTION public.mark_dm_messages_read(p_channel_id TEXT)
RETURNS INTEGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_now_ms BIGINT := (extract(epoch from timezone('utc'::text, now())) * 1000)::bigint;
    v_updated INTEGER := 0;
BEGIN
    IF v_uid IS NULL OR NOT public.is_dm_channel_participant(p_channel_id) THEN
        RETURN 0;
    END IF;

    UPDATE public.campus_chat_messages
    SET is_delivered = true,
        delivered_at_ms = COALESCE(delivered_at_ms, v_now_ms),
        is_read = true,
        read_at_ms = COALESCE(read_at_ms, v_now_ms)
    WHERE channel_id = p_channel_id
      AND NOT public.is_current_campus_user(sender_id)
      AND (is_read = false OR is_delivered = false);

    GET DIAGNOSTICS v_updated = ROW_COUNT;

    UPDATE public.campus_dm_participants
    SET last_delivered_at_ms = GREATEST(last_delivered_at_ms, v_now_ms),
        last_read_at_ms = GREATEST(last_read_at_ms, v_now_ms)
    WHERE conversation_id = p_channel_id
      AND user_id = v_uid;

    RETURN v_updated;
END;
$$;

REVOKE ALL ON FUNCTION public.mark_dm_messages_read(TEXT) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.mark_dm_messages_read(TEXT) TO authenticated;

CREATE OR REPLACE FUNCTION public.toggle_dm_message_reaction(
    p_message_id TEXT,
    p_reaction TEXT DEFAULT NULL
)
RETURNS VOID
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_channel_id TEXT;
    v_sender_id TEXT;
BEGIN
    IF auth.uid() IS NULL THEN
        RAISE EXCEPTION 'Authentication is required' USING ERRCODE = '42501';
    END IF;

    SELECT m.channel_id, m.sender_id
    INTO v_channel_id, v_sender_id
    FROM public.campus_chat_messages AS m
    WHERE m.id = p_message_id;

    IF NOT FOUND THEN
        RETURN;
    END IF;

    IF NOT (public.is_current_campus_user(v_sender_id) OR public.is_dm_channel_participant(v_channel_id)) THEN
        RAISE EXCEPTION 'Not authorized to react to this message' USING ERRCODE = '42501';
    END IF;

    UPDATE public.campus_chat_messages
    SET reaction = NULLIF(BTRIM(p_reaction), '')
    WHERE id = p_message_id;
END;
$$;

REVOKE ALL ON FUNCTION public.toggle_dm_message_reaction(TEXT, TEXT) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.toggle_dm_message_reaction(TEXT, TEXT) TO authenticated;

-- 2g. Realtime publication coverage for conversations and typing tables
ALTER TABLE public.campus_dm_conversations REPLICA IDENTITY FULL;
ALTER TABLE public.campus_dm_typing REPLICA IDENTITY FULL;
ALTER TABLE public.campus_channel_typing REPLICA IDENTITY FULL;

DO $$
BEGIN
    ALTER PUBLICATION supabase_realtime ADD TABLE public.campus_dm_conversations;
EXCEPTION
    WHEN duplicate_object THEN NULL;
    WHEN undefined_object THEN NULL;
END $$;

DO $$
BEGIN
    ALTER PUBLICATION supabase_realtime ADD TABLE public.campus_dm_typing;
EXCEPTION
    WHEN duplicate_object THEN NULL;
    WHEN undefined_object THEN NULL;
END $$;

DO $$
BEGIN
    ALTER PUBLICATION supabase_realtime ADD TABLE public.campus_channel_typing;
EXCEPTION
    WHEN duplicate_object THEN NULL;
    WHEN undefined_object THEN NULL;
END $$;
