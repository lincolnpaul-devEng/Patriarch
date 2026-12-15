-- =============================================================================
-- Fix: direct messages leaking into other accounts' inboxes.
--
-- Root cause: DM membership was decided with fuzzy LIKE patterns such as
--     channel_id LIKE 'dm_' || student_id || '_%'
--     channel_id LIKE '%_' || student_id
-- In LIKE, "_" is a single-character wildcard and the patterns are open-ended, so a user
-- whose id is a prefix/suffix of someone else's id (e.g. "12" vs "123", or
-- "mike@uni.ac.ke" vs "jmike@uni.ac.ke") was treated as a participant of THEIR chats.
-- The insert trigger then permanently recorded that third party in
-- campus_dm_participants, and RLS let them read (and get notified of) every message.
-- Additionally, any user could INSERT themselves into any conversation's participants.
--
-- This migration:
--   1. Adds dm_channel_has_identity(): exact whole-segment membership test (no wildcards).
--   2. Rewrites is_dm_channel_participant() to use it.
--   3. Rewrites handle_dm_message_insert() so only the sender and the exact peer are indexed.
--   4. Restricts self-joining campus_dm_participants to conversations you really belong to.
--   5. Purges participant rows that were added by the old fuzzy matching.
-- =============================================================================

-- 1. Exact membership test for canonical dm_{a}_{b} channel ids --------------
CREATE OR REPLACE FUNCTION public.dm_channel_has_identity(p_channel_id TEXT, p_identity TEXT)
RETURNS BOOLEAN
LANGUAGE sql
IMMUTABLE
SET search_path = ''
AS $$
    WITH v AS (
        SELECT LOWER(BTRIM(COALESCE(p_channel_id, ''))) AS c,
               LOWER(BTRIM(COALESCE(p_identity, '')))   AS i
    )
    SELECT v.i <> ''
       AND LEFT(v.c, 3) = 'dm_'
       AND char_length(v.c) > char_length(v.i) + 4          -- peer segment must be non-empty
       AND (
            LEFT(v.c, char_length(v.i) + 4) = 'dm_' || v.i || '_'
            OR RIGHT(v.c, char_length(v.i) + 1) = '_' || v.i
       )
    FROM v;
$$;

REVOKE ALL ON FUNCTION public.dm_channel_has_identity(TEXT, TEXT) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.dm_channel_has_identity(TEXT, TEXT) TO authenticated;

-- True when the given campusprofile row is an exact participant of the channel.
CREATE OR REPLACE FUNCTION public.dm_channel_has_profile(
    p_channel_id TEXT,
    p_user_id UUID,
    p_student_id TEXT,
    p_university_email TEXT
)
RETURNS BOOLEAN
LANGUAGE sql
IMMUTABLE
SET search_path = ''
AS $$
    SELECT public.dm_channel_has_identity(p_channel_id, p_student_id)
        OR public.dm_channel_has_identity(p_channel_id, p_university_email)
        OR public.dm_channel_has_identity(p_channel_id, p_user_id::text);
$$;

REVOKE ALL ON FUNCTION public.dm_channel_has_profile(TEXT, UUID, TEXT, TEXT) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.dm_channel_has_profile(TEXT, UUID, TEXT, TEXT) TO authenticated;

-- 2. Strict participant check -------------------------------------------------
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
              AND public.dm_channel_has_profile(p_channel_id, p.user_id, p.student_id, p.university_email)
        )
    );
$$;

REVOKE ALL ON FUNCTION public.is_dm_channel_participant(TEXT) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.is_dm_channel_participant(TEXT) TO authenticated;

-- 3. Insert trigger: index only the sender and the exact peer -----------------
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

    -- Index the sender and the exact canonical peer (whole-segment match only).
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
          OR public.dm_channel_has_profile(NEW.channel_id, p.user_id, p.student_id, p.university_email)
      )
    ON CONFLICT (conversation_id, user_id) DO NOTHING;

    -- Opportunistic cleanup of stale ephemeral DM typing indicators (>30s)
    DELETE FROM public.campus_dm_typing
    WHERE updated_at_epoch_ms < (now_ms - 30000);

    RETURN NEW;
END;
$$;

-- 4. No more self-joining arbitrary conversations -----------------------------
DROP POLICY IF EXISTS "Users join own dm conversation" ON public.campus_dm_participants;
CREATE POLICY "Users join own dm conversation"
    ON public.campus_dm_participants FOR INSERT
    TO authenticated
    WITH CHECK (
        user_id = auth.uid()
        AND EXISTS (
            SELECT 1
            FROM public.campusprofile AS p
            WHERE p.user_id = auth.uid()
              AND public.dm_channel_has_profile(conversation_id, p.user_id, p.student_id, p.university_email)
        )
    );

-- 5. Purge participant rows created by the old fuzzy matching -----------------
-- Keep a row only if the user is an exact participant of the channel id, or has
-- actually sent a message in that conversation.
DELETE FROM public.campus_dm_participants AS dp
WHERE NOT EXISTS (
        SELECT 1
        FROM public.campusprofile AS p
        WHERE p.user_id = dp.user_id
          AND public.dm_channel_has_profile(dp.conversation_id, p.user_id, p.student_id, p.university_email)
    )
  AND NOT EXISTS (
        SELECT 1
        FROM public.campus_chat_messages AS m
        JOIN public.campusprofile AS p ON p.user_id = dp.user_id
        WHERE m.channel_id = dp.conversation_id
          AND LOWER(BTRIM(m.sender_id)) IN (
              LOWER(p.user_id::text),
              LOWER(NULLIF(BTRIM(p.student_id), '')),
              LOWER(NULLIF(BTRIM(p.university_email), ''))
          )
    );
