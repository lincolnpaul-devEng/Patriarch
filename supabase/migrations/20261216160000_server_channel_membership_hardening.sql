-- =============================================================================
-- Migration: Server, Channel, and Membership Hardening + Complete Feature RPCs
-- Covers P0 Security & RBAC, Atomic Invite Redemption, Moderation/Bans/Mutes,
-- Server Member Settings, Channel Read States, Reactions, Polls, Boosts, Reports,
-- Server Guide, Channels & Roles, and Trigram Search / Presence Integration.
-- =============================================================================

CREATE EXTENSION IF NOT EXISTS pg_trgm;

-- -----------------------------------------------------------------------------
-- 1. Role Hierarchy Helpers
-- -----------------------------------------------------------------------------

CREATE OR REPLACE FUNCTION public.server_role_rank(p_role TEXT)
RETURNS INTEGER
LANGUAGE sql
IMMUTABLE
SET search_path = ''
AS $$
    SELECT CASE UPPER(BTRIM(COALESCE(p_role, '')))
        WHEN 'OWNER' THEN 4
        WHEN 'ADMIN' THEN 3
        WHEN 'MODERATOR' THEN 2
        WHEN 'CONTRIBUTOR' THEN 1
        WHEN 'MEMBER' THEN 0
        ELSE -1
    END;
$$;

CREATE OR REPLACE FUNCTION public.current_user_server_rank(p_server_id TEXT)
RETURNS INTEGER
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_server_id TEXT := BTRIM(COALESCE(p_server_id, ''));
    v_is_owner BOOLEAN := false;
    v_member_rank INTEGER := -1;
BEGIN
    IF v_uid IS NULL OR v_server_id = '' THEN
        RETURN -1;
    END IF;

    SELECT EXISTS (
        SELECT 1
        FROM public.servers s
        WHERE s.id = v_server_id
          AND public.is_current_campus_user(s.owner_id)
    )
    INTO v_is_owner;

    IF v_is_owner THEN
        RETURN 4;
    END IF;

    SELECT COALESCE(MAX(public.server_role_rank(m.role)), -1)
    INTO v_member_rank
    FROM public.server_members m
    WHERE m.server_id = v_server_id
      AND public.is_current_campus_user(m.user_id);

    RETURN COALESCE(v_member_rank, -1);
END;
$$;

CREATE OR REPLACE FUNCTION public.is_server_member(p_server_id TEXT)
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
    SELECT public.current_user_server_rank(p_server_id) >= 0;
$$;

REVOKE ALL ON FUNCTION public.server_role_rank(TEXT) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.server_role_rank(TEXT) TO authenticated;
REVOKE ALL ON FUNCTION public.current_user_server_rank(TEXT) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.current_user_server_rank(TEXT) TO authenticated;
REVOKE ALL ON FUNCTION public.is_server_member(TEXT) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.is_server_member(TEXT) TO authenticated;

-- -----------------------------------------------------------------------------
-- 2. Schema Extensions on Existing Server Tables
-- -----------------------------------------------------------------------------

ALTER TABLE public.servers
    ADD COLUMN IF NOT EXISTS invite_code TEXT NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS is_public BOOLEAN NOT NULL DEFAULT true,
    ADD COLUMN IF NOT EXISTS boost_count INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS guide_welcome_message TEXT NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS guide_checklist_json JSONB NOT NULL DEFAULT '[]'::jsonb,
    ADD COLUMN IF NOT EXISTS role_tags_json JSONB NOT NULL DEFAULT '[]'::jsonb;

ALTER TABLE public.server_channels
    ADD COLUMN IF NOT EXISTS is_private BOOLEAN NOT NULL DEFAULT false,
    ADD COLUMN IF NOT EXISTS min_write_role TEXT NOT NULL DEFAULT 'MEMBER',
    ADD COLUMN IF NOT EXISTS updated_at BIGINT NOT NULL DEFAULT 0;

UPDATE public.server_channels
SET min_write_role = 'MODERATOR'
WHERE LOWER(COALESCE(channel_type, '')) IN ('rules', 'announcements')
  AND min_write_role = 'MEMBER';

ALTER TABLE public.server_rules
    ADD COLUMN IF NOT EXISTS updated_at BIGINT NOT NULL DEFAULT 0;

ALTER TABLE public.server_members
    ADD COLUMN IF NOT EXISTS muted_until_epoch_ms BIGINT DEFAULT NULL;

CREATE INDEX IF NOT EXISTS idx_server_members_server_joined
    ON public.server_members(server_id, joined_at_epoch_ms DESC, id);

CREATE INDEX IF NOT EXISTS idx_server_members_display_name_trgm
    ON public.server_members USING gin (display_name gin_trgm_ops);

CREATE INDEX IF NOT EXISTS idx_server_members_handle_trgm
    ON public.server_members USING gin (handle gin_trgm_ops);

ALTER TABLE public.campus_server_channel_messages
    ADD COLUMN IF NOT EXISTS is_pinned BOOLEAN NOT NULL DEFAULT false,
    ADD COLUMN IF NOT EXISTS pinned_by TEXT DEFAULT NULL,
    ADD COLUMN IF NOT EXISTS pinned_at_epoch_ms BIGINT DEFAULT NULL,
    ADD COLUMN IF NOT EXISTS thread_parent_id TEXT DEFAULT NULL,
    ADD COLUMN IF NOT EXISTS message_type TEXT NOT NULL DEFAULT 'text',
    ADD COLUMN IF NOT EXISTS metadata_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    ADD COLUMN IF NOT EXISTS reactions_json JSONB NOT NULL DEFAULT '{}'::jsonb;

CREATE INDEX IF NOT EXISTS idx_channel_msgs_pinned
    ON public.campus_server_channel_messages(channel_id, is_pinned)
    WHERE is_pinned = true;

CREATE INDEX IF NOT EXISTS idx_channel_msgs_thread
    ON public.campus_server_channel_messages(thread_parent_id)
    WHERE thread_parent_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_channel_msgs_text_trgm
    ON public.campus_server_channel_messages USING gin (text gin_trgm_ops);

-- -----------------------------------------------------------------------------
-- 3. New Domain Tables
-- -----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS public.server_bans (
    id TEXT PRIMARY KEY,
    server_id TEXT NOT NULL REFERENCES public.servers(id) ON DELETE CASCADE,
    user_id TEXT NOT NULL,
    banned_by TEXT NOT NULL,
    reason TEXT NOT NULL DEFAULT '',
    expires_at_epoch_ms BIGINT DEFAULT NULL,
    created_at_epoch_ms BIGINT NOT NULL,
    CONSTRAINT uq_server_bans_server_user UNIQUE (server_id, user_id)
);

CREATE INDEX IF NOT EXISTS idx_server_bans_lookup
    ON public.server_bans(server_id, user_id);

CREATE TABLE IF NOT EXISTS public.server_member_settings (
    id TEXT PRIMARY KEY,
    server_id TEXT NOT NULL REFERENCES public.servers(id) ON DELETE CASCADE,
    user_id TEXT NOT NULL,
    notification_level TEXT NOT NULL DEFAULT 'All Messages',
    show_all_channels BOOLEAN NOT NULL DEFAULT true,
    hide_muted_channels BOOLEAN NOT NULL DEFAULT false,
    muted_channel_ids JSONB NOT NULL DEFAULT '[]'::jsonb,
    allow_direct_messages BOOLEAN NOT NULL DEFAULT true,
    allow_message_requests BOOLEAN NOT NULL DEFAULT true,
    completed_guide_steps JSONB NOT NULL DEFAULT '[]'::jsonb,
    selected_tags JSONB NOT NULL DEFAULT '[]'::jsonb,
    updated_at_epoch_ms BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_server_member_settings UNIQUE (server_id, user_id)
);

CREATE INDEX IF NOT EXISTS idx_server_member_settings_user
    ON public.server_member_settings(user_id, server_id);

CREATE TABLE IF NOT EXISTS public.channel_read_states (
    id TEXT PRIMARY KEY,
    server_id TEXT NOT NULL REFERENCES public.servers(id) ON DELETE CASCADE,
    channel_id TEXT NOT NULL REFERENCES public.server_channels(id) ON DELETE CASCADE,
    user_id TEXT NOT NULL,
    last_read_message_id TEXT DEFAULT NULL,
    last_read_epoch_ms BIGINT NOT NULL DEFAULT 0,
    updated_at_epoch_ms BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_channel_read_states UNIQUE (channel_id, user_id)
);

CREATE INDEX IF NOT EXISTS idx_channel_read_states_user_server
    ON public.channel_read_states(user_id, server_id);

CREATE TABLE IF NOT EXISTS public.server_reports (
    id TEXT PRIMARY KEY,
    server_id TEXT NOT NULL REFERENCES public.servers(id) ON DELETE CASCADE,
    reporter_id TEXT NOT NULL,
    reason TEXT NOT NULL,
    details TEXT NOT NULL DEFAULT '',
    status TEXT NOT NULL DEFAULT 'OPEN',
    created_at_epoch_ms BIGINT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_server_reports_server
    ON public.server_reports(server_id, created_at_epoch_ms DESC);

CREATE TABLE IF NOT EXISTS public.server_boosts (
    id TEXT PRIMARY KEY,
    server_id TEXT NOT NULL REFERENCES public.servers(id) ON DELETE CASCADE,
    user_id TEXT NOT NULL,
    created_at_epoch_ms BIGINT NOT NULL,
    CONSTRAINT uq_server_boosts_server_user UNIQUE (server_id, user_id)
);

CREATE INDEX IF NOT EXISTS idx_server_boosts_server
    ON public.server_boosts(server_id);

CREATE TABLE IF NOT EXISTS public.server_audit_logs (
    id TEXT PRIMARY KEY,
    server_id TEXT NOT NULL REFERENCES public.servers(id) ON DELETE CASCADE,
    actor_id TEXT NOT NULL,
    action TEXT NOT NULL,
    target_id TEXT DEFAULT NULL,
    details TEXT NOT NULL DEFAULT '',
    created_at_epoch_ms BIGINT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_server_audit_logs_server_ts
    ON public.server_audit_logs(server_id, created_at_epoch_ms DESC);

CREATE OR REPLACE FUNCTION public.is_user_banned_from_server(p_server_id TEXT, p_user_id TEXT)
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
    SELECT EXISTS (
        SELECT 1
        FROM public.server_bans b
        WHERE b.server_id = BTRIM(COALESCE(p_server_id, ''))
          AND LOWER(BTRIM(b.user_id)) = LOWER(BTRIM(COALESCE(p_user_id, '')))
          AND (
              b.expires_at_epoch_ms IS NULL
              OR b.expires_at_epoch_ms > (extract(epoch from timezone('utc'::text, now())) * 1000)::bigint
          )
    );
$$;

REVOKE ALL ON FUNCTION public.is_user_banned_from_server(TEXT, TEXT) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.is_user_banned_from_server(TEXT, TEXT) TO authenticated;

-- -----------------------------------------------------------------------------
-- 4. Privilege Escalation Guard Triggers
-- -----------------------------------------------------------------------------

CREATE OR REPLACE FUNCTION public.guard_server_member_role_mutation()
RETURNS TRIGGER
LANGUAGE plpgsql
SET search_path = ''
AS $$
BEGIN
    IF current_setting('app.allow_role_mutation', true) = 'true' THEN
        RETURN NEW;
    END IF;
    IF auth.uid() IS NOT NULL AND (
        NEW.role IS DISTINCT FROM OLD.role OR
        NEW.role_title IS DISTINCT FROM OLD.role_title OR
        NEW.role_color_hex IS DISTINCT FROM OLD.role_color_hex OR
        NEW.badge IS DISTINCT FROM OLD.badge OR
        NEW.muted_until_epoch_ms IS DISTINCT FROM OLD.muted_until_epoch_ms OR
        NEW.server_id IS DISTINCT FROM OLD.server_id OR
        NEW.user_id IS DISTINCT FROM OLD.user_id
    ) THEN
        RAISE EXCEPTION 'Role and moderation fields can only be modified via server RPCs'
            USING ERRCODE = '42501';
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_guard_server_member_role_escalation ON public.server_members;
CREATE TRIGGER trg_guard_server_member_role_escalation
    BEFORE UPDATE ON public.server_members
    FOR EACH ROW
    EXECUTE FUNCTION public.guard_server_member_role_mutation();

CREATE OR REPLACE FUNCTION public.guard_server_owner_mutation()
RETURNS TRIGGER
LANGUAGE plpgsql
SET search_path = ''
AS $$
BEGIN
    IF current_setting('app.allow_owner_mutation', true) = 'true' THEN
        RETURN NEW;
    END IF;
    IF auth.uid() IS NOT NULL AND (
        NEW.owner_id IS DISTINCT FROM OLD.owner_id OR
        NEW.boost_count IS DISTINCT FROM OLD.boost_count
    ) THEN
        RAISE EXCEPTION 'Owner transfer and boost count must use server RPCs'
            USING ERRCODE = '42501';
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_guard_server_owner_mutation ON public.servers;
CREATE TRIGGER trg_guard_server_owner_mutation
    BEFORE UPDATE ON public.servers
    FOR EACH ROW
    EXECUTE FUNCTION public.guard_server_owner_mutation();

-- -----------------------------------------------------------------------------
-- 5. Hierarchical RBAC RLS Policies
-- -----------------------------------------------------------------------------

-- servers
DROP POLICY IF EXISTS "Public can view servers" ON public.servers;
DROP POLICY IF EXISTS "Owner creates server" ON public.servers;
DROP POLICY IF EXISTS "Owner edits server" ON public.servers;
DROP POLICY IF EXISTS "Owner deletes server" ON public.servers;
CREATE POLICY "Authenticated views public or joined servers"
    ON public.servers FOR SELECT TO authenticated
    USING (is_public = true OR public.is_server_member(id));
CREATE POLICY "Owner creates server"
    ON public.servers FOR INSERT TO authenticated
    WITH CHECK (public.is_current_campus_user(owner_id));
CREATE POLICY "Admin or owner edits server"
    ON public.servers FOR UPDATE TO authenticated
    USING (public.current_user_server_rank(id) >= 3)
    WITH CHECK (public.current_user_server_rank(id) >= 3);
CREATE POLICY "Owner deletes server"
    ON public.servers FOR DELETE TO authenticated
    USING (public.current_user_server_rank(id) = 4);

-- server_members
DROP POLICY IF EXISTS "Public can view server members" ON public.server_members;
DROP POLICY IF EXISTS "Join server as member" ON public.server_members;
DROP POLICY IF EXISTS "Edit self or owned server member" ON public.server_members;
DROP POLICY IF EXISTS "Leave server or remove owned member" ON public.server_members;
CREATE POLICY "Authenticated views public or joined server members"
    ON public.server_members FOR SELECT TO authenticated
    USING (
        public.is_server_member(server_id)
        OR EXISTS (SELECT 1 FROM public.servers s WHERE s.id = server_id AND s.is_public = true)
    );
CREATE POLICY "Join public server as member if not banned"
    ON public.server_members FOR INSERT TO authenticated
    WITH CHECK (
        public.is_current_campus_user(user_id)
        AND UPPER(COALESCE(role, 'MEMBER')) = 'MEMBER'
        AND NOT public.is_user_banned_from_server(server_id, user_id)
        AND EXISTS (SELECT 1 FROM public.servers s WHERE s.id = server_id AND s.is_public = true)
    );
CREATE POLICY "Member updates own display profile fields"
    ON public.server_members FOR UPDATE TO authenticated
    USING (public.is_current_campus_user(user_id))
    WITH CHECK (public.is_current_campus_user(user_id));
CREATE POLICY "Self leave or moderator kick non-owner"
    ON public.server_members FOR DELETE TO authenticated
    USING (
        public.is_current_campus_user(user_id)
        OR (
            public.current_user_server_rank(server_id) >= 2
            AND public.current_user_server_rank(server_id) > public.server_role_rank(role)
        )
    );

-- server_channels
DROP POLICY IF EXISTS "Public can view server channels" ON public.server_channels;
DROP POLICY IF EXISTS "Owner creates channel" ON public.server_channels;
DROP POLICY IF EXISTS "Owner edits channel" ON public.server_channels;
DROP POLICY IF EXISTS "Owner deletes channel" ON public.server_channels;
CREATE POLICY "Authenticated views public or joined server channels"
    ON public.server_channels FOR SELECT TO authenticated
    USING (
        public.is_server_member(server_id)
        OR EXISTS (SELECT 1 FROM public.servers s WHERE s.id = server_id AND s.is_public = true)
    );
CREATE POLICY "Admin or owner creates channel"
    ON public.server_channels FOR INSERT TO authenticated
    WITH CHECK (public.current_user_server_rank(server_id) >= 3);
CREATE POLICY "Admin or owner edits channel"
    ON public.server_channels FOR UPDATE TO authenticated
    USING (public.current_user_server_rank(server_id) >= 3)
    WITH CHECK (public.current_user_server_rank(server_id) >= 3);
CREATE POLICY "Admin or owner deletes channel"
    ON public.server_channels FOR DELETE TO authenticated
    USING (public.current_user_server_rank(server_id) >= 3);

-- server_rules
DROP POLICY IF EXISTS "Public can view server rules" ON public.server_rules;
DROP POLICY IF EXISTS "Owner creates rule" ON public.server_rules;
DROP POLICY IF EXISTS "Owner edits rule" ON public.server_rules;
DROP POLICY IF EXISTS "Owner deletes rule" ON public.server_rules;
CREATE POLICY "Authenticated views public or joined server rules"
    ON public.server_rules FOR SELECT TO authenticated
    USING (
        public.is_server_member(server_id)
        OR EXISTS (SELECT 1 FROM public.servers s WHERE s.id = server_id AND s.is_public = true)
    );
CREATE POLICY "Admin or owner creates rule"
    ON public.server_rules FOR INSERT TO authenticated
    WITH CHECK (public.current_user_server_rank(server_id) >= 3);
CREATE POLICY "Admin or owner edits rule"
    ON public.server_rules FOR UPDATE TO authenticated
    USING (public.current_user_server_rank(server_id) >= 3)
    WITH CHECK (public.current_user_server_rank(server_id) >= 3);
CREATE POLICY "Admin or owner deletes rule"
    ON public.server_rules FOR DELETE TO authenticated
    USING (public.current_user_server_rank(server_id) >= 3);

-- server_invites (non-members cannot scrape; redemption goes through redeem_server_invite RPC)
DROP POLICY IF EXISTS "Public can view server invites" ON public.server_invites;
DROP POLICY IF EXISTS "Member creates invite" ON public.server_invites;
DROP POLICY IF EXISTS "Inviter edits invite" ON public.server_invites;
DROP POLICY IF EXISTS "Members view server invites" ON public.server_invites;
DROP POLICY IF EXISTS "Inviter or mod updates invite" ON public.server_invites;
DROP POLICY IF EXISTS "Inviter or mod deletes invite" ON public.server_invites;
CREATE POLICY "Members view server invites"
    ON public.server_invites FOR SELECT TO authenticated
    USING (public.is_server_member(server_id));
CREATE POLICY "Member creates invite"
    ON public.server_invites FOR INSERT TO authenticated
    WITH CHECK (
        public.is_current_campus_user(inviter_id)
        AND public.is_server_member(server_id)
    );
CREATE POLICY "Inviter or mod updates invite"
    ON public.server_invites FOR UPDATE TO authenticated
    USING (
        public.is_current_campus_user(inviter_id)
        OR public.current_user_server_rank(server_id) >= 2
    )
    WITH CHECK (
        public.is_current_campus_user(inviter_id)
        OR public.current_user_server_rank(server_id) >= 2
    );
CREATE POLICY "Inviter or mod deletes invite"
    ON public.server_invites FOR DELETE TO authenticated
    USING (
        public.is_current_campus_user(inviter_id)
        OR public.current_user_server_rank(server_id) >= 2
    );

-- campus_server_channel_messages (enforce membership, not muted, channel min_write_role, mod delete/pin)
DROP POLICY IF EXISTS "Member reads channel messages" ON public.campus_server_channel_messages;
DROP POLICY IF EXISTS "Member sends own channel messages" ON public.campus_server_channel_messages;
DROP POLICY IF EXISTS "Sender edits channel messages" ON public.campus_server_channel_messages;
DROP POLICY IF EXISTS "Sender deletes channel messages" ON public.campus_server_channel_messages;
DROP POLICY IF EXISTS "Member or mod updates channel messages" ON public.campus_server_channel_messages;
DROP POLICY IF EXISTS "Sender or mod deletes channel messages" ON public.campus_server_channel_messages;

CREATE POLICY "Member reads channel messages"
    ON public.campus_server_channel_messages FOR SELECT TO authenticated
    USING (public.is_server_member(server_id));

CREATE POLICY "Member sends own channel messages"
    ON public.campus_server_channel_messages FOR INSERT TO authenticated
    WITH CHECK (
        public.is_current_campus_user(sender_id)
        AND EXISTS (
            SELECT 1
            FROM public.server_channels c
            WHERE c.id = channel_id
              AND c.server_id = campus_server_channel_messages.server_id
              AND public.current_user_server_rank(c.server_id) >= GREATEST(0, public.server_role_rank(c.min_write_role))
        )
        AND NOT EXISTS (
            SELECT 1
            FROM public.server_members m
            WHERE m.server_id = campus_server_channel_messages.server_id
              AND public.is_current_campus_user(m.user_id)
              AND m.muted_until_epoch_ms IS NOT NULL
              AND m.muted_until_epoch_ms > (extract(epoch from timezone('utc'::text, now())) * 1000)::bigint
        )
    );

CREATE POLICY "Member or mod updates channel messages"
    ON public.campus_server_channel_messages FOR UPDATE TO authenticated
    USING (
        public.is_current_campus_user(sender_id)
        OR public.current_user_server_rank(server_id) >= 2
    )
    WITH CHECK (
        public.is_current_campus_user(sender_id)
        OR public.current_user_server_rank(server_id) >= 2
    );

CREATE POLICY "Sender or mod deletes channel messages"
    ON public.campus_server_channel_messages FOR DELETE TO authenticated
    USING (
        public.is_current_campus_user(sender_id)
        OR public.current_user_server_rank(server_id) >= 2
    );

-- RLS for new tables
ALTER TABLE public.server_bans ENABLE ROW LEVEL SECURITY;
CREATE POLICY "Mods view server bans" ON public.server_bans
    FOR SELECT TO authenticated USING (public.current_user_server_rank(server_id) >= 2);
CREATE POLICY "Mods manage server bans" ON public.server_bans
    FOR ALL TO authenticated
    USING (public.current_user_server_rank(server_id) >= 2)
    WITH CHECK (public.current_user_server_rank(server_id) >= 2);

ALTER TABLE public.server_member_settings ENABLE ROW LEVEL SECURITY;
CREATE POLICY "Users manage own server settings" ON public.server_member_settings
    FOR ALL TO authenticated
    USING (public.is_current_campus_user(user_id))
    WITH CHECK (public.is_current_campus_user(user_id));

ALTER TABLE public.channel_read_states ENABLE ROW LEVEL SECURITY;
CREATE POLICY "Users manage own channel read states" ON public.channel_read_states
    FOR ALL TO authenticated
    USING (public.is_current_campus_user(user_id))
    WITH CHECK (public.is_current_campus_user(user_id));

ALTER TABLE public.server_reports ENABLE ROW LEVEL SECURITY;
CREATE POLICY "Members submit reports" ON public.server_reports
    FOR INSERT TO authenticated
    WITH CHECK (public.is_current_campus_user(reporter_id));
CREATE POLICY "Reporters or admins view reports" ON public.server_reports
    FOR SELECT TO authenticated
    USING (public.is_current_campus_user(reporter_id) OR public.current_user_server_rank(server_id) >= 3);

ALTER TABLE public.server_boosts ENABLE ROW LEVEL SECURITY;
CREATE POLICY "Authenticated view server boosts" ON public.server_boosts
    FOR SELECT TO authenticated
    USING (public.is_server_member(server_id) OR public.is_current_campus_user(user_id));

ALTER TABLE public.server_audit_logs ENABLE ROW LEVEL SECURITY;
CREATE POLICY "Mods view server audit logs" ON public.server_audit_logs
    FOR SELECT TO authenticated
    USING (public.current_user_server_rank(server_id) >= 2);

-- -----------------------------------------------------------------------------
-- 6. Hardened & New SECURITY DEFINER RPCs
-- -----------------------------------------------------------------------------

-- Replace create_server_atomic to require authenticated caller & support is_public + starter_channels
DROP FUNCTION IF EXISTS public.create_server_atomic(TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT);
CREATE OR REPLACE FUNCTION public.create_server_atomic(
    p_server_id TEXT,
    p_name TEXT,
    p_category TEXT,
    p_description TEXT DEFAULT '',
    p_owner_id TEXT DEFAULT '',
    p_owner_display_name TEXT DEFAULT 'Campus Founder',
    p_owner_handle TEXT DEFAULT '@founder',
    p_owner_avatar_url TEXT DEFAULT NULL,
    p_avatar_res_name TEXT DEFAULT 'server_codesistency',
    p_banner_res_name TEXT DEFAULT NULL,
    p_invite_code TEXT DEFAULT '',
    p_is_public BOOLEAN DEFAULT true,
    p_starter_channels JSONB DEFAULT NULL
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_now_ms BIGINT := (extract(epoch from clock_timestamp()) * 1000)::bigint;
    v_clean_name TEXT;
    v_invite_code TEXT;
    v_existing_owner TEXT;
    v_real_owner_name TEXT;
    v_owner_handle TEXT;
    v_owner_avatar TEXT;
    v_ch JSONB;
    v_idx INTEGER := 3;
    v_ch_name TEXT;
    v_ch_cat TEXT;
    v_ch_type TEXT;
    v_result jsonb;
BEGIN
    IF v_uid IS NULL OR NOT public.is_current_campus_user(p_owner_id) THEN
        RAISE EXCEPTION 'Authenticated owner matching caller session is required'
            USING ERRCODE = '42501';
    END IF;

    SELECT s.owner_id INTO v_existing_owner
    FROM public.servers s
    WHERE s.id = p_server_id;

    IF FOUND AND NOT public.is_current_campus_user(v_existing_owner) THEN
        RAISE EXCEPTION 'Cannot overwrite another owner''s server'
            USING ERRCODE = '42501';
    END IF;

    SELECT cp.full_name, cp.avatar_url
    INTO v_real_owner_name, v_owner_avatar
    FROM public.campusprofile cp
    WHERE cp.user_id = v_uid
    LIMIT 1;

    v_real_owner_name := COALESCE(NULLIF(BTRIM(v_real_owner_name), ''), NULLIF(BTRIM(p_owner_display_name), ''), 'Campus Founder');
    v_owner_avatar := COALESCE(p_owner_avatar_url, v_owner_avatar);
    v_owner_handle := '@' || LOWER(REGEXP_REPLACE(v_real_owner_name, '[^a-zA-Z0-9_]', '', 'g'));
    IF v_owner_handle = '@' THEN
        v_owner_handle := COALESCE(NULLIF(BTRIM(p_owner_handle), ''), '@founder');
    END IF;

    v_clean_name := COALESCE(NULLIF(BTRIM(p_name), ''), 'New Server');

    IF p_invite_code IS NULL OR BTRIM(p_invite_code) = '' THEN
        v_invite_code := UPPER(REGEXP_REPLACE(LEFT(v_clean_name, 10), '[^a-zA-Z0-9]', '-', 'g'))
            || '-' || UPPER(SUBSTRING(gen_random_uuid()::TEXT, 1, 6));
    ELSE
        v_invite_code := UPPER(BTRIM(p_invite_code));
    END IF;

    INSERT INTO public.servers (
        id, name, category, description, owner_id, owner_display_name, owner_handle,
        owner_avatar_url, avatar_res_name, banner_res_name, is_verified, member_count,
        invite_code, is_public, created_at_epoch_ms
    ) VALUES (
        p_server_id,
        v_clean_name,
        COALESCE(NULLIF(BTRIM(p_category), ''), 'Community'),
        COALESCE(p_description, ''),
        p_owner_id,
        v_real_owner_name,
        v_owner_handle,
        v_owner_avatar,
        COALESCE(NULLIF(p_avatar_res_name, ''), 'server_codesistency'),
        p_banner_res_name,
        false,
        1,
        v_invite_code,
        COALESCE(p_is_public, true),
        v_now_ms
    )
    ON CONFLICT (id) DO UPDATE SET
        name = EXCLUDED.name,
        category = EXCLUDED.category,
        description = EXCLUDED.description,
        avatar_res_name = EXCLUDED.avatar_res_name,
        banner_res_name = EXCLUDED.banner_res_name,
        is_public = EXCLUDED.is_public,
        updated_at = timezone('utc'::text, now());

    PERFORM set_config('app.allow_role_mutation', 'true', true);
    INSERT INTO public.server_members (
        id, server_id, user_id, display_name, handle, role, role_title,
        role_color_hex, avatar_url, avatar_res_name, is_online, custom_status,
        joined_at_epoch_ms, badge
    ) VALUES (
        p_server_id || ':' || p_owner_id,
        p_server_id,
        p_owner_id,
        v_real_owner_name,
        v_owner_handle,
        'OWNER',
        'Server Owner',
        4278205288,
        v_owner_avatar,
        COALESCE(NULLIF(p_avatar_res_name, ''), 'server_codesistency'),
        true,
        'Server Founder',
        v_now_ms,
        'Owner'
    )
    ON CONFLICT (server_id, user_id) DO UPDATE SET
        role = 'OWNER',
        role_title = 'Server Owner',
        display_name = EXCLUDED.display_name,
        handle = EXCLUDED.handle,
        avatar_url = EXCLUDED.avatar_url;

    INSERT INTO public.server_channels (
        id, server_id, name, category_name, channel_type, topic, is_unread, order_index,
        min_write_role, created_at_epoch_ms, updated_at
    ) VALUES
    ('ch_' || p_server_id || '_rules', p_server_id, 'rules', 'WELCOME', 'rules',
     'Official server rules and safety policies.', false, 1, 'MODERATOR', v_now_ms, v_now_ms),
    ('ch_' || p_server_id || '_announcements', p_server_id, 'announcements', 'WELCOME', 'announcements',
     'Updates, events, and broadcast announcements.', false, 2, 'MODERATOR', v_now_ms, v_now_ms),
    ('ch_' || p_server_id || '_general', p_server_id, 'general', 'TEXT CHANNELS', 'text',
     'General discussion and hangout lounge.', false, 3, 'MEMBER', v_now_ms, v_now_ms)
    ON CONFLICT (server_id, name) DO NOTHING;

    IF p_starter_channels IS NOT NULL AND jsonb_typeof(p_starter_channels) = 'array' THEN
        FOR v_ch IN SELECT * FROM jsonb_array_elements(p_starter_channels)
        LOOP
            v_idx := v_idx + 1;
            v_ch_name := LOWER(REGEXP_REPLACE(BTRIM(COALESCE(v_ch->>'name', '')), '[^a-zA-Z0-9_-]', '-', 'g'));
            v_ch_cat := COALESCE(NULLIF(BTRIM(v_ch->>'category'), ''), 'TEXT CHANNELS');
            v_ch_type := LOWER(COALESCE(NULLIF(BTRIM(v_ch->>'type'), ''), 'text'));
            IF v_ch_name <> '' THEN
                INSERT INTO public.server_channels (
                    id, server_id, name, category_name, channel_type, topic, is_unread, order_index,
                    min_write_role, created_at_epoch_ms, updated_at
                ) VALUES (
                    'ch_' || p_server_id || '_' || v_ch_name,
                    p_server_id,
                    v_ch_name,
                    v_ch_cat,
                    v_ch_type,
                    COALESCE(v_ch->>'topic', ''),
                    false,
                    v_idx,
                    CASE WHEN v_ch_type IN ('rules', 'announcements') THEN 'MODERATOR' ELSE 'MEMBER' END,
                    v_now_ms,
                    v_now_ms
                ) ON CONFLICT (server_id, name) DO NOTHING;
            END IF;
        END LOOP;
    END IF;

    INSERT INTO public.server_rules (id, server_id, rule_index, title, description, updated_at) VALUES
    ('rule_' || p_server_id || '_1', p_server_id, 1, 'Be Respectful',
     'Maintain civility and respect toward all campus peers and community members.', v_now_ms),
    ('rule_' || p_server_id || '_2', p_server_id, 2, 'No Spam or Unsolicited Promotion',
     'Keep chat channels relevant to the server topics and avoid spamming links.', v_now_ms),
    ('rule_' || p_server_id || '_3', p_server_id, 3, 'Follow Moderation Directions',
     'Direct any concerns to server admins or moderators.', v_now_ms)
    ON CONFLICT (server_id, rule_index) DO NOTHING;

    INSERT INTO public.server_invites (
        code, server_id, server_name, inviter_id, inviter_name,
        expires_at_epoch_ms, max_uses, uses_count, is_revoked
    ) VALUES (
        v_invite_code, p_server_id, v_clean_name, p_owner_id, v_real_owner_name,
        v_now_ms + (7 * 86400000::bigint), 0, 0, false
    ) ON CONFLICT (code) DO NOTHING;

    SELECT jsonb_build_object(
        'id', p_server_id,
        'name', v_clean_name,
        'category', COALESCE(NULLIF(BTRIM(p_category), ''), 'Community'),
        'description', COALESCE(p_description, ''),
        'owner_id', p_owner_id,
        'invite_code', v_invite_code,
        'is_public', COALESCE(p_is_public, true),
        'member_count', 1,
        'created_at_epoch_ms', v_now_ms
    ) INTO v_result;

    RETURN v_result;
END;
$$;

REVOKE ALL ON FUNCTION public.create_server_atomic(TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, BOOLEAN, JSONB) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.create_server_atomic(TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, BOOLEAN, JSONB) TO authenticated;

-- Create server invite (persisted in Supabase + returned cleanly)
CREATE OR REPLACE FUNCTION public.create_server_invite(
    p_server_id TEXT,
    p_max_uses INTEGER DEFAULT 0,
    p_expires_in_hours INTEGER DEFAULT 168
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_server RECORD;
    v_inviter_id TEXT;
    v_inviter_name TEXT;
    v_now_ms BIGINT := (extract(epoch from clock_timestamp()) * 1000)::bigint;
    v_expires_ms BIGINT;
    v_slug TEXT;
    v_code TEXT;
BEGIN
    IF v_uid IS NULL OR NOT public.is_server_member(p_server_id) THEN
        RAISE EXCEPTION 'Only server members can create invites' USING ERRCODE = '42501';
    END IF;

    SELECT id, name INTO v_server FROM public.servers WHERE id = p_server_id;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Server not found' USING ERRCODE = 'P0002';
    END IF;

    SELECT COALESCE(NULLIF(BTRIM(cp.student_id), ''), NULLIF(BTRIM(cp.university_email), ''), cp.user_id::text),
           COALESCE(NULLIF(BTRIM(cp.full_name), ''), 'Campus Member')
    INTO v_inviter_id, v_inviter_name
    FROM public.campusprofile cp
    WHERE cp.user_id = v_uid
    LIMIT 1;

    IF v_inviter_id IS NULL THEN
        RAISE EXCEPTION 'Campus profile required to create invite' USING ERRCODE = '42501';
    END IF;

    v_slug := UPPER(REGEXP_REPLACE(LEFT(v_server.name, 8), '[^a-zA-Z0-9]', '-', 'g'));
    IF BTRIM(v_slug, '-') = '' THEN
        v_slug := 'CAMPUS';
    END IF;
    v_code := v_slug || '-' || UPPER(SUBSTRING(gen_random_uuid()::TEXT, 1, 6));

    IF COALESCE(p_expires_in_hours, 168) <= 0 THEN
        v_expires_ms := 9223372036854775807;
    ELSE
        v_expires_ms := v_now_ms + (p_expires_in_hours::bigint * 3600000::bigint);
    END IF;

    INSERT INTO public.server_invites (
        code, server_id, server_name, inviter_id, inviter_name,
        expires_at_epoch_ms, max_uses, uses_count, is_revoked
    ) VALUES (
        v_code, p_server_id, v_server.name, v_inviter_id, v_inviter_name,
        v_expires_ms, GREATEST(0, COALESCE(p_max_uses, 0)), 0, false
    );

    UPDATE public.servers
    SET invite_code = v_code,
        updated_at = timezone('utc'::text, now())
    WHERE id = p_server_id;

    RETURN jsonb_build_object(
        'code', v_code,
        'server_id', p_server_id,
        'server_name', v_server.name,
        'inviter_id', v_inviter_id,
        'inviter_name', v_inviter_name,
        'expires_at_epoch_ms', v_expires_ms,
        'max_uses', GREATEST(0, COALESCE(p_max_uses, 0)),
        'uses_count', 0,
        'is_revoked', false
    );
END;
$$;

REVOKE ALL ON FUNCTION public.create_server_invite(TEXT, INTEGER, INTEGER) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.create_server_invite(TEXT, INTEGER, INTEGER) TO authenticated;

-- Revoke invite
CREATE OR REPLACE FUNCTION public.revoke_server_invite(p_code TEXT)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_invite RECORD;
BEGIN
    IF v_uid IS NULL THEN
        RAISE EXCEPTION 'Authentication required' USING ERRCODE = '42501';
    END IF;

    SELECT * INTO v_invite FROM public.server_invites WHERE code = UPPER(BTRIM(p_code));
    IF NOT FOUND THEN
        RETURN false;
    END IF;

    IF NOT public.is_current_campus_user(v_invite.inviter_id)
       AND public.current_user_server_rank(v_invite.server_id) < 2 THEN
        RAISE EXCEPTION 'Not authorized to revoke this invite' USING ERRCODE = '42501';
    END IF;

    UPDATE public.server_invites SET is_revoked = true WHERE code = v_invite.code;
    RETURN true;
END;
$$;

REVOKE ALL ON FUNCTION public.revoke_server_invite(TEXT) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.revoke_server_invite(TEXT) TO authenticated;

-- Atomic Invite Redemption with FOR UPDATE Row Lock + Ban Check + Idempotent Join
CREATE OR REPLACE FUNCTION public.redeem_server_invite(p_code TEXT)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_now_ms BIGINT := (extract(epoch from clock_timestamp()) * 1000)::bigint;
    v_clean_code TEXT := UPPER(BTRIM(COALESCE(p_code, '')));
    v_invite public.server_invites%ROWTYPE;
    v_server public.servers%ROWTYPE;
    v_caller_id TEXT;
    v_caller_name TEXT;
    v_caller_avatar TEXT;
    v_caller_handle TEXT;
    v_inserted_id TEXT;
BEGIN
    IF v_uid IS NULL THEN
        RAISE EXCEPTION 'Authentication required to join a server' USING ERRCODE = '42501';
    END IF;
    IF v_clean_code = '' THEN
        RAISE EXCEPTION 'Invite code is required' USING ERRCODE = '22023';
    END IF;

    SELECT * INTO v_invite
    FROM public.server_invites
    WHERE UPPER(code) = v_clean_code
    FOR UPDATE;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Invite link is invalid or does not exist' USING ERRCODE = 'P0002';
    END IF;

    IF v_invite.is_revoked THEN
        RAISE EXCEPTION 'This invite link has been revoked' USING ERRCODE = '42501';
    END IF;

    IF v_invite.expires_at_epoch_ms > 0 AND v_invite.expires_at_epoch_ms < v_now_ms THEN
        RAISE EXCEPTION 'This invite link has expired' USING ERRCODE = '22023';
    END IF;

    IF v_invite.max_uses > 0 AND v_invite.uses_count >= v_invite.max_uses THEN
        RAISE EXCEPTION 'This invite link has reached its maximum uses' USING ERRCODE = '22023';
    END IF;

    SELECT * INTO v_server FROM public.servers WHERE id = v_invite.server_id;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Target server no longer exists' USING ERRCODE = 'P0002';
    END IF;

    SELECT COALESCE(NULLIF(BTRIM(cp.student_id), ''), NULLIF(BTRIM(cp.university_email), ''), cp.user_id::text),
           cp.full_name,
           cp.avatar_url
    INTO v_caller_id, v_caller_name, v_caller_avatar
    FROM public.campusprofile cp
    WHERE cp.user_id = v_uid
    LIMIT 1;

    IF v_caller_id IS NULL OR v_caller_name IS NULL OR BTRIM(v_caller_name) = '' THEN
        RAISE EXCEPTION 'Complete your campus profile before joining a server' USING ERRCODE = '42501';
    END IF;

    IF public.is_user_banned_from_server(v_server.id, v_caller_id)
       OR public.is_user_banned_from_server(v_server.id, v_uid::text) THEN
        RAISE EXCEPTION 'You are banned from this server' USING ERRCODE = '42501';
    END IF;

    v_caller_handle := '@' || LOWER(REGEXP_REPLACE(v_caller_name, '[^a-zA-Z0-9_]', '', 'g'));
    IF v_caller_handle = '@' THEN
        v_caller_handle := '@student';
    END IF;

    INSERT INTO public.server_members (
        id, server_id, user_id, display_name, handle, role, role_title,
        role_color_hex, avatar_url, avatar_res_name, is_online, joined_at_epoch_ms
    ) VALUES (
        v_server.id || ':' || v_caller_id,
        v_server.id,
        v_caller_id,
        v_caller_name,
        v_caller_handle,
        'MEMBER',
        'Member',
        4284245104,
        v_caller_avatar,
        COALESCE(v_caller_avatar, ''),
        true,
        v_now_ms
    )
    ON CONFLICT (server_id, user_id) DO NOTHING
    RETURNING id INTO v_inserted_id;

    IF v_inserted_id IS NOT NULL THEN
        UPDATE public.server_invites
        SET uses_count = uses_count + 1
        WHERE code = v_invite.code;
    END IF;

    RETURN jsonb_build_object(
        'server_id', v_server.id,
        'server_name', v_server.name,
        'already_member', (v_inserted_id IS NULL)
    );
END;
$$;

REVOKE ALL ON FUNCTION public.redeem_server_invite(TEXT) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.redeem_server_invite(TEXT) TO authenticated;

-- Update member role safely (enforces caller rank > target rank & caller rank > new rank)
CREATE OR REPLACE FUNCTION public.update_server_member_role(
    p_server_id TEXT,
    p_target_user_id TEXT,
    p_new_role TEXT,
    p_role_title TEXT,
    p_role_color_hex BIGINT
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_caller_rank INTEGER;
    v_target public.server_members%ROWTYPE;
    v_target_rank INTEGER;
    v_new_role_upper TEXT := UPPER(BTRIM(COALESCE(p_new_role, 'MEMBER')));
    v_new_rank INTEGER;
    v_now_ms BIGINT := (extract(epoch from clock_timestamp()) * 1000)::bigint;
BEGIN
    IF v_uid IS NULL THEN
        RAISE EXCEPTION 'Authentication required' USING ERRCODE = '42501';
    END IF;

    v_caller_rank := public.current_user_server_rank(p_server_id);
    IF v_caller_rank < 3 THEN
        RAISE EXCEPTION 'Only server Owners and Admins can change member roles' USING ERRCODE = '42501';
    END IF;

    v_new_rank := public.server_role_rank(v_new_role_upper);
    IF v_new_rank < 0 OR v_new_rank >= 4 THEN
        RAISE EXCEPTION 'Invalid target role % (use transfer_server_ownership for OWNER)', v_new_role_upper USING ERRCODE = '22023';
    END IF;

    SELECT * INTO v_target
    FROM public.server_members
    WHERE server_id = p_server_id
      AND LOWER(user_id) = LOWER(BTRIM(p_target_user_id))
    FOR UPDATE;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Target member not found' USING ERRCODE = 'P0002';
    END IF;

    v_target_rank := public.server_role_rank(v_target.role);
    IF v_caller_rank <= v_target_rank OR v_caller_rank <= v_new_rank THEN
        RAISE EXCEPTION 'Insufficient rank to assign role % to this member', v_new_role_upper USING ERRCODE = '42501';
    END IF;

    PERFORM set_config('app.allow_role_mutation', 'true', true);
    UPDATE public.server_members
    SET role = v_new_role_upper,
        role_title = COALESCE(NULLIF(BTRIM(p_role_title), ''), INITCAP(LOWER(v_new_role_upper))),
        role_color_hex = COALESCE(p_role_color_hex, 4284245104),
        updated_at = timezone('utc'::text, now())
    WHERE id = v_target.id;

    INSERT INTO public.server_audit_logs (id, server_id, actor_id, action, target_id, details, created_at_epoch_ms)
    VALUES (
        'log_' || gen_random_uuid()::text, p_server_id, v_uid::text, 'ROLE_UPDATED',
        v_target.user_id, 'Role changed to ' || v_new_role_upper, v_now_ms
    );

    RETURN jsonb_build_object(
        'server_id', p_server_id,
        'user_id', v_target.user_id,
        'role', v_new_role_upper,
        'role_title', COALESCE(NULLIF(BTRIM(p_role_title), ''), INITCAP(LOWER(v_new_role_upper)))
    );
END;
$$;

REVOKE ALL ON FUNCTION public.update_server_member_role(TEXT, TEXT, TEXT, TEXT, BIGINT) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.update_server_member_role(TEXT, TEXT, TEXT, TEXT, BIGINT) TO authenticated;

-- Kick or Ban server member
CREATE OR REPLACE FUNCTION public.kick_or_ban_server_member(
    p_server_id TEXT,
    p_target_user_id TEXT,
    p_ban BOOLEAN DEFAULT false,
    p_reason TEXT DEFAULT '',
    p_duration_hours INTEGER DEFAULT NULL
)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_caller_rank INTEGER;
    v_target public.server_members%ROWTYPE;
    v_target_rank INTEGER;
    v_now_ms BIGINT := (extract(epoch from clock_timestamp()) * 1000)::bigint;
    v_expires_ms BIGINT := NULL;
BEGIN
    IF v_uid IS NULL THEN
        RAISE EXCEPTION 'Authentication required' USING ERRCODE = '42501';
    END IF;

    v_caller_rank := public.current_user_server_rank(p_server_id);
    IF v_caller_rank < 2 THEN
        RAISE EXCEPTION 'Only Moderators, Admins, and Owners can kick or ban members' USING ERRCODE = '42501';
    END IF;

    SELECT * INTO v_target
    FROM public.server_members
    WHERE server_id = p_server_id
      AND LOWER(user_id) = LOWER(BTRIM(p_target_user_id))
    FOR UPDATE;

    IF FOUND THEN
        v_target_rank := public.server_role_rank(v_target.role);
        IF v_caller_rank <= v_target_rank THEN
            RAISE EXCEPTION 'Insufficient rank to moderate this member' USING ERRCODE = '42501';
        END IF;
        DELETE FROM public.server_members WHERE id = v_target.id;
    END IF;

    IF p_ban THEN
        IF p_duration_hours IS NOT NULL AND p_duration_hours > 0 THEN
            v_expires_ms := v_now_ms + (p_duration_hours::bigint * 3600000::bigint);
        END IF;

        INSERT INTO public.server_bans (id, server_id, user_id, banned_by, reason, expires_at_epoch_ms, created_at_epoch_ms)
        VALUES (
            p_server_id || ':' || COALESCE(v_target.user_id, BTRIM(p_target_user_id)),
            p_server_id,
            COALESCE(v_target.user_id, BTRIM(p_target_user_id)),
            v_uid::text,
            COALESCE(BTRIM(p_reason), ''),
            v_expires_ms,
            v_now_ms
        )
        ON CONFLICT (server_id, user_id) DO UPDATE SET
            banned_by = EXCLUDED.banned_by,
            reason = EXCLUDED.reason,
            expires_at_epoch_ms = EXCLUDED.expires_at_epoch_ms,
            created_at_epoch_ms = EXCLUDED.created_at_epoch_ms;
    END IF;

    INSERT INTO public.server_audit_logs (id, server_id, actor_id, action, target_id, details, created_at_epoch_ms)
    VALUES (
        'log_' || gen_random_uuid()::text, p_server_id, v_uid::text,
        CASE WHEN p_ban THEN 'MEMBER_BANNED' ELSE 'MEMBER_KICKED' END,
        COALESCE(v_target.user_id, BTRIM(p_target_user_id)),
        COALESCE(BTRIM(p_reason), ''),
        v_now_ms
    );

    RETURN true;
END;
$$;

REVOKE ALL ON FUNCTION public.kick_or_ban_server_member(TEXT, TEXT, BOOLEAN, TEXT, INTEGER) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.kick_or_ban_server_member(TEXT, TEXT, BOOLEAN, TEXT, INTEGER) TO authenticated;

-- Unban member
CREATE OR REPLACE FUNCTION public.unban_server_member(
    p_server_id TEXT,
    p_target_user_id TEXT
)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_now_ms BIGINT := (extract(epoch from clock_timestamp()) * 1000)::bigint;
BEGIN
    IF v_uid IS NULL OR public.current_user_server_rank(p_server_id) < 2 THEN
        RAISE EXCEPTION 'Only Moderators+ can unban members' USING ERRCODE = '42501';
    END IF;

    DELETE FROM public.server_bans
    WHERE server_id = p_server_id
      AND LOWER(user_id) = LOWER(BTRIM(p_target_user_id));

    INSERT INTO public.server_audit_logs (id, server_id, actor_id, action, target_id, details, created_at_epoch_ms)
    VALUES ('log_' || gen_random_uuid()::text, p_server_id, v_uid::text, 'MEMBER_UNBANNED', BTRIM(p_target_user_id), '', v_now_ms);

    RETURN true;
END;
$$;

REVOKE ALL ON FUNCTION public.unban_server_member(TEXT, TEXT) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.unban_server_member(TEXT, TEXT) TO authenticated;

-- Mute / Timeout member
CREATE OR REPLACE FUNCTION public.mute_server_member(
    p_server_id TEXT,
    p_target_user_id TEXT,
    p_duration_minutes INTEGER
)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_caller_rank INTEGER;
    v_target public.server_members%ROWTYPE;
    v_now_ms BIGINT := (extract(epoch from clock_timestamp()) * 1000)::bigint;
    v_muted_until BIGINT := NULL;
BEGIN
    IF v_uid IS NULL THEN
        RAISE EXCEPTION 'Authentication required' USING ERRCODE = '42501';
    END IF;

    v_caller_rank := public.current_user_server_rank(p_server_id);
    IF v_caller_rank < 2 THEN
        RAISE EXCEPTION 'Only Moderators+ can mute members' USING ERRCODE = '42501';
    END IF;

    SELECT * INTO v_target
    FROM public.server_members
    WHERE server_id = p_server_id
      AND LOWER(user_id) = LOWER(BTRIM(p_target_user_id))
    FOR UPDATE;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Member not found' USING ERRCODE = 'P0002';
    END IF;

    IF v_caller_rank <= public.server_role_rank(v_target.role) THEN
        RAISE EXCEPTION 'Insufficient rank to timeout this member' USING ERRCODE = '42501';
    END IF;

    IF COALESCE(p_duration_minutes, 0) > 0 THEN
        v_muted_until := v_now_ms + (p_duration_minutes::bigint * 60000::bigint);
    END IF;

    PERFORM set_config('app.allow_role_mutation', 'true', true);
    UPDATE public.server_members
    SET muted_until_epoch_ms = v_muted_until,
        updated_at = timezone('utc'::text, now())
    WHERE id = v_target.id;

    INSERT INTO public.server_audit_logs (id, server_id, actor_id, action, target_id, details, created_at_epoch_ms)
    VALUES (
        'log_' || gen_random_uuid()::text, p_server_id, v_uid::text,
        CASE WHEN v_muted_until IS NULL THEN 'MEMBER_UNMUTED' ELSE 'MEMBER_TIMED_OUT' END,
        v_target.user_id,
        COALESCE(p_duration_minutes, 0)::text || ' min',
        v_now_ms
    );

    RETURN true;
END;
$$;

REVOKE ALL ON FUNCTION public.mute_server_member(TEXT, TEXT, INTEGER) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.mute_server_member(TEXT, TEXT, INTEGER) TO authenticated;

-- Explicit Server Ownership Transfer
CREATE OR REPLACE FUNCTION public.transfer_server_ownership(
    p_server_id TEXT,
    p_new_owner_id TEXT
)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_server public.servers%ROWTYPE;
    v_new_owner public.server_members%ROWTYPE;
    v_now_ms BIGINT := (extract(epoch from clock_timestamp()) * 1000)::bigint;
BEGIN
    IF v_uid IS NULL THEN
        RAISE EXCEPTION 'Authentication required' USING ERRCODE = '42501';
    END IF;

    SELECT * INTO v_server FROM public.servers WHERE id = p_server_id FOR UPDATE;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Server not found' USING ERRCODE = 'P0002';
    END IF;

    IF NOT public.is_current_campus_user(v_server.owner_id) THEN
        RAISE EXCEPTION 'Only the server owner can transfer ownership' USING ERRCODE = '42501';
    END IF;

    SELECT * INTO v_new_owner
    FROM public.server_members
    WHERE server_id = p_server_id
      AND LOWER(user_id) = LOWER(BTRIM(p_new_owner_id))
    FOR UPDATE;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'New owner must already be a member of the server' USING ERRCODE = 'P0002';
    END IF;

    IF public.is_current_campus_user(v_new_owner.user_id) THEN
        RETURN true;
    END IF;

    PERFORM set_config('app.allow_owner_mutation', 'true', true);
    PERFORM set_config('app.allow_role_mutation', 'true', true);

    UPDATE public.servers
    SET owner_id = v_new_owner.user_id,
        owner_display_name = v_new_owner.display_name,
        owner_handle = v_new_owner.handle,
        owner_avatar_url = v_new_owner.avatar_url,
        updated_at = timezone('utc'::text, now())
    WHERE id = p_server_id;

    UPDATE public.server_members
    SET role = 'ADMIN',
        role_title = 'Admin',
        role_color_hex = 4283975154,
        badge = 'Admin',
        updated_at = timezone('utc'::text, now())
    WHERE server_id = p_server_id
      AND public.is_current_campus_user(user_id)
      AND id <> v_new_owner.id;

    UPDATE public.server_members
    SET role = 'OWNER',
        role_title = 'Server Owner',
        role_color_hex = 4278205288,
        badge = 'Owner',
        updated_at = timezone('utc'::text, now())
    WHERE id = v_new_owner.id;

    INSERT INTO public.server_audit_logs (id, server_id, actor_id, action, target_id, details, created_at_epoch_ms)
    VALUES ('log_' || gen_random_uuid()::text, p_server_id, v_uid::text, 'OWNERSHIP_TRANSFERRED', v_new_owner.user_id, '', v_now_ms);

    RETURN true;
END;
$$;

REVOKE ALL ON FUNCTION public.transfer_server_ownership(TEXT, TEXT) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.transfer_server_ownership(TEXT, TEXT) TO authenticated;

-- Toggle Server Boost
CREATE OR REPLACE FUNCTION public.toggle_server_boost(p_server_id TEXT)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_caller_id TEXT;
    v_boosted BOOLEAN := false;
    v_count INTEGER := 0;
    v_level INTEGER := 0;
    v_now_ms BIGINT := (extract(epoch from clock_timestamp()) * 1000)::bigint;
BEGIN
    IF v_uid IS NULL OR NOT public.is_server_member(p_server_id) THEN
        RAISE EXCEPTION 'Only server members can boost this server' USING ERRCODE = '42501';
    END IF;

    SELECT COALESCE(NULLIF(BTRIM(cp.student_id), ''), NULLIF(BTRIM(cp.university_email), ''), cp.user_id::text)
    INTO v_caller_id
    FROM public.campusprofile cp
    WHERE cp.user_id = v_uid
    LIMIT 1;

    IF v_caller_id IS NULL THEN
        v_caller_id := v_uid::text;
    END IF;

    IF EXISTS (
        SELECT 1 FROM public.server_boosts
        WHERE server_id = p_server_id AND LOWER(user_id) = LOWER(v_caller_id)
    ) THEN
        DELETE FROM public.server_boosts
        WHERE server_id = p_server_id AND LOWER(user_id) = LOWER(v_caller_id);
        v_boosted := false;
    ELSE
        INSERT INTO public.server_boosts (id, server_id, user_id, created_at_epoch_ms)
        VALUES (p_server_id || ':' || v_caller_id, p_server_id, v_caller_id, v_now_ms)
        ON CONFLICT (server_id, user_id) DO NOTHING;
        v_boosted := true;
    END IF;

    SELECT COUNT(*)::integer INTO v_count
    FROM public.server_boosts
    WHERE server_id = p_server_id;

    PERFORM set_config('app.allow_owner_mutation', 'true', true);
    UPDATE public.servers
    SET boost_count = v_count,
        updated_at = timezone('utc'::text, now())
    WHERE id = p_server_id;

    v_level := CASE
        WHEN v_count >= 14 THEN 3
        WHEN v_count >= 7 THEN 2
        WHEN v_count >= 2 THEN 1
        ELSE 0
    END;

    RETURN jsonb_build_object(
        'boosted', v_boosted,
        'boost_count', v_count,
        'level', v_level
    );
END;
$$;

REVOKE ALL ON FUNCTION public.toggle_server_boost(TEXT) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.toggle_server_boost(TEXT) TO authenticated;

-- Toggle Channel Message Reaction (persisted JSON map {emoji: [userIds]})
CREATE OR REPLACE FUNCTION public.toggle_channel_message_reaction(
    p_message_id TEXT,
    p_emoji TEXT
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_msg public.campus_server_channel_messages%ROWTYPE;
    v_reactions JSONB;
    v_arr JSONB;
    v_clean_emoji TEXT := BTRIM(COALESCE(p_emoji, ''));
    v_uid_str TEXT;
    v_new_arr JSONB;
    v_total INTEGER := 0;
    v_k TEXT;
    v_v JSONB;
BEGIN
    IF v_uid IS NULL OR v_clean_emoji = '' THEN
        RAISE EXCEPTION 'Authentication and emoji required' USING ERRCODE = '22023';
    END IF;
    v_uid_str := v_uid::text;

    SELECT * INTO v_msg
    FROM public.campus_server_channel_messages
    WHERE id = p_message_id
    FOR UPDATE;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Message not found' USING ERRCODE = 'P0002';
    END IF;

    IF NOT public.is_server_member(v_msg.server_id) THEN
        RAISE EXCEPTION 'Only server members can react to messages' USING ERRCODE = '42501';
    END IF;

    v_reactions := COALESCE(v_msg.reactions_json, '{}'::jsonb);
    v_arr := COALESCE(v_reactions->v_clean_emoji, '[]'::jsonb);

    IF v_arr ? v_uid_str THEN
        SELECT COALESCE(jsonb_agg(elem), '[]'::jsonb)
        INTO v_new_arr
        FROM jsonb_array_elements_text(v_arr) AS elem
        WHERE elem <> v_uid_str;
    ELSE
        v_new_arr := v_arr || to_jsonb(v_uid_str);
    END IF;

    IF jsonb_array_length(v_new_arr) = 0 THEN
        v_reactions := v_reactions - v_clean_emoji;
    ELSE
        v_reactions := jsonb_set(v_reactions, ARRAY[v_clean_emoji], v_new_arr, true);
    END IF;

    FOR v_k, v_v IN SELECT * FROM jsonb_each(v_reactions)
    LOOP
        IF jsonb_typeof(v_v) = 'array' THEN
            v_total := v_total + jsonb_array_length(v_v);
        END IF;
    END LOOP;

    UPDATE public.campus_server_channel_messages
    SET reactions_json = v_reactions,
        reaction_count = v_total
    WHERE id = p_message_id;

    RETURN jsonb_build_object(
        'reactions_json', v_reactions,
        'reaction_count', v_total
    );
END;
$$;

REVOKE ALL ON FUNCTION public.toggle_channel_message_reaction(TEXT, TEXT) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.toggle_channel_message_reaction(TEXT, TEXT) TO authenticated;

-- Vote in Channel Poll
CREATE OR REPLACE FUNCTION public.vote_channel_poll(
    p_message_id TEXT,
    p_option_index INTEGER
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_msg public.campus_server_channel_messages%ROWTYPE;
    v_meta JSONB;
    v_votes JSONB;
    v_options JSONB;
BEGIN
    IF v_uid IS NULL THEN
        RAISE EXCEPTION 'Authentication required' USING ERRCODE = '42501';
    END IF;

    SELECT * INTO v_msg
    FROM public.campus_server_channel_messages
    WHERE id = p_message_id
    FOR UPDATE;

    IF NOT FOUND OR v_msg.message_type <> 'poll' THEN
        RAISE EXCEPTION 'Poll message not found' USING ERRCODE = 'P0002';
    END IF;

    IF NOT public.is_server_member(v_msg.server_id) THEN
        RAISE EXCEPTION 'Only server members can vote' USING ERRCODE = '42501';
    END IF;

    v_meta := COALESCE(v_msg.metadata_json, '{}'::jsonb);
    v_options := COALESCE(v_meta->'options', '[]'::jsonb);
    IF p_option_index < 0 OR p_option_index >= jsonb_array_length(v_options) THEN
        RAISE EXCEPTION 'Invalid poll option index' USING ERRCODE = '22023';
    END IF;

    v_votes := COALESCE(v_meta->'votes', '{}'::jsonb);
    v_votes := jsonb_set(v_votes, ARRAY[v_uid::text], to_jsonb(p_option_index), true);
    v_meta := jsonb_set(v_meta, ARRAY['votes'], v_votes, true);

    UPDATE public.campus_server_channel_messages
    SET metadata_json = v_meta
    WHERE id = p_message_id;

    RETURN v_meta;
END;
$$;

REVOKE ALL ON FUNCTION public.vote_channel_poll(TEXT, INTEGER) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.vote_channel_poll(TEXT, INTEGER) TO authenticated;

-- Mark Channel(s) Read (cross-device sync)
CREATE OR REPLACE FUNCTION public.mark_server_channels_read(
    p_server_id TEXT,
    p_channel_id TEXT DEFAULT NULL
)
RETURNS BIGINT
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_now_ms BIGINT := (extract(epoch from clock_timestamp()) * 1000)::bigint;
    v_caller_id TEXT;
BEGIN
    IF v_uid IS NULL OR NOT public.is_server_member(p_server_id) THEN
        RETURN 0;
    END IF;

    SELECT COALESCE(NULLIF(BTRIM(cp.student_id), ''), NULLIF(BTRIM(cp.university_email), ''), cp.user_id::text)
    INTO v_caller_id
    FROM public.campusprofile cp
    WHERE cp.user_id = v_uid
    LIMIT 1;
    v_caller_id := COALESCE(v_caller_id, v_uid::text);

    INSERT INTO public.channel_read_states (id, server_id, channel_id, user_id, last_read_epoch_ms, updated_at_epoch_ms)
    SELECT c.id || ':' || v_caller_id, c.server_id, c.id, v_caller_id, v_now_ms, v_now_ms
    FROM public.server_channels c
    WHERE c.server_id = p_server_id
      AND (p_channel_id IS NULL OR c.id = p_channel_id)
    ON CONFLICT (channel_id, user_id) DO UPDATE SET
        last_read_epoch_ms = EXCLUDED.last_read_epoch_ms,
        updated_at_epoch_ms = EXCLUDED.updated_at_epoch_ms;

    RETURN v_now_ms;
END;
$$;

REVOKE ALL ON FUNCTION public.mark_server_channels_read(TEXT, TEXT) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.mark_server_channels_read(TEXT, TEXT) TO authenticated;

-- Cursor-paginated Trigram Member Search with Real 75s-TTL Presence
CREATE OR REPLACE FUNCTION public.search_server_members(
    p_server_id TEXT,
    p_query TEXT DEFAULT '',
    p_limit INTEGER DEFAULT 50,
    p_cursor_joined_ms BIGINT DEFAULT NULL
)
RETURNS TABLE (
    id TEXT,
    server_id TEXT,
    user_id TEXT,
    display_name TEXT,
    handle TEXT,
    role TEXT,
    role_title TEXT,
    role_color_hex BIGINT,
    avatar_url TEXT,
    avatar_res_name TEXT,
    is_online BOOLEAN,
    custom_status TEXT,
    joined_at_epoch_ms BIGINT,
    badge TEXT,
    muted_until_epoch_ms BIGINT
)
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_now_ms BIGINT := (extract(epoch from timezone('utc'::text, now())) * 1000)::bigint;
    v_q TEXT := BTRIM(COALESCE(p_query, ''));
    v_lim INTEGER := LEAST(GREATEST(COALESCE(p_limit, 50), 1), 100);
BEGIN
    IF v_uid IS NULL THEN
        RETURN;
    END IF;
    IF NOT public.is_server_member(p_server_id)
       AND NOT EXISTS (SELECT 1 FROM public.servers s WHERE s.id = p_server_id AND s.is_public = true) THEN
        RETURN;
    END IF;

    RETURN QUERY
    SELECT
        m.id,
        m.server_id,
        m.user_id,
        COALESCE(NULLIF(BTRIM(cp.full_name), ''), m.display_name) AS display_name,
        m.handle,
        m.role,
        m.role_title,
        m.role_color_hex,
        COALESCE(cp.avatar_url, m.avatar_url) AS avatar_url,
        m.avatar_res_name,
        CASE
            WHEN cp.is_online_status_visible = false THEN false
            WHEN up.is_online = true AND up.last_seen_epoch_ms >= (v_now_ms - 75000) THEN true
            ELSE false
        END AS is_online,
        m.custom_status,
        m.joined_at_epoch_ms,
        m.badge,
        m.muted_until_epoch_ms
    FROM public.server_members m
    LEFT JOIN public.campusprofile cp
      ON LOWER(COALESCE(cp.student_id, '')) = LOWER(m.user_id)
      OR LOWER(COALESCE(cp.university_email, '')) = LOWER(m.user_id)
      OR cp.user_id::text = LOWER(m.user_id)
    LEFT JOIN public.campus_user_presence up
      ON LOWER(up.user_id) = LOWER(m.user_id)
    WHERE m.server_id = p_server_id
      AND (
          v_q = ''
          OR m.display_name ILIKE '%' || v_q || '%'
          OR COALESCE(cp.full_name, '') ILIKE '%' || v_q || '%'
          OR m.handle ILIKE '%' || v_q || '%'
      )
      AND (p_cursor_joined_ms IS NULL OR m.joined_at_epoch_ms < p_cursor_joined_ms)
    ORDER BY m.joined_at_epoch_ms DESC, m.id DESC
    LIMIT v_lim;
END;
$$;

REVOKE ALL ON FUNCTION public.search_server_members(TEXT, TEXT, INTEGER, BIGINT) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.search_server_members(TEXT, TEXT, INTEGER, BIGINT) TO authenticated;

-- Search Channel Messages (server-side trigram-accelerated)
CREATE OR REPLACE FUNCTION public.search_channel_messages(
    p_channel_id TEXT,
    p_query TEXT,
    p_limit INTEGER DEFAULT 40
)
RETURNS SETOF public.campus_server_channel_messages
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_server_id TEXT;
    v_q TEXT := BTRIM(COALESCE(p_query, ''));
    v_lim INTEGER := LEAST(GREATEST(COALESCE(p_limit, 40), 1), 100);
BEGIN
    IF v_uid IS NULL OR v_q = '' THEN
        RETURN;
    END IF;

    SELECT server_id INTO v_server_id FROM public.server_channels WHERE id = p_channel_id;
    IF v_server_id IS NULL OR NOT public.is_server_member(v_server_id) THEN
        RETURN;
    END IF;

    RETURN QUERY
    SELECT m.*
    FROM public.campus_server_channel_messages m
    WHERE m.channel_id = p_channel_id
      AND m.text ILIKE '%' || v_q || '%'
    ORDER BY m.timestamp_epoch_ms DESC
    LIMIT v_lim;
END;
$$;

REVOKE ALL ON FUNCTION public.search_channel_messages(TEXT, TEXT, INTEGER) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.search_channel_messages(TEXT, TEXT, INTEGER) TO authenticated;

-- -----------------------------------------------------------------------------
-- 7. Realtime Publication for New Tables
-- -----------------------------------------------------------------------------

ALTER TABLE public.server_bans REPLICA IDENTITY FULL;
ALTER TABLE public.server_boosts REPLICA IDENTITY FULL;
ALTER TABLE public.server_member_settings REPLICA IDENTITY FULL;
ALTER TABLE public.channel_read_states REPLICA IDENTITY FULL;

DO $$
BEGIN
    ALTER PUBLICATION supabase_realtime ADD TABLE
        public.server_bans,
        public.server_boosts,
        public.server_member_settings,
        public.channel_read_states;
EXCEPTION
    WHEN duplicate_object THEN NULL;
    WHEN undefined_object THEN NULL;
END $$;
