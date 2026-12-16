-- =============================================================================
-- Real server-backed user online presence & last-seen tracking
-- Replaces client-side fake isOnline defaults with server-UTC heartbeat + TTL.
-- =============================================================================

CREATE TABLE IF NOT EXISTS public.campus_user_presence (
    user_id TEXT PRIMARY KEY,
    auth_user_id UUID REFERENCES auth.users(id) ON DELETE CASCADE,
    is_online BOOLEAN NOT NULL DEFAULT false,
    last_seen_epoch_ms BIGINT NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now())
);

CREATE INDEX IF NOT EXISTS idx_campus_user_presence_online_seen
    ON public.campus_user_presence(is_online, last_seen_epoch_ms DESC);

CREATE INDEX IF NOT EXISTS idx_campus_user_presence_auth_uid
    ON public.campus_user_presence(auth_user_id);

ALTER TABLE public.campus_user_presence ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "Authenticated users read presence" ON public.campus_user_presence;
CREATE POLICY "Authenticated users read presence"
    ON public.campus_user_presence FOR SELECT
    TO authenticated
    USING (true);

DROP POLICY IF EXISTS "Users insert own presence" ON public.campus_user_presence;
CREATE POLICY "Users insert own presence"
    ON public.campus_user_presence FOR INSERT
    TO authenticated
    WITH CHECK (public.is_current_campus_user(user_id));

DROP POLICY IF EXISTS "Users update own presence" ON public.campus_user_presence;
CREATE POLICY "Users update own presence"
    ON public.campus_user_presence FOR UPDATE
    TO authenticated
    USING (public.is_current_campus_user(user_id))
    WITH CHECK (public.is_current_campus_user(user_id));

DROP POLICY IF EXISTS "Users delete own presence" ON public.campus_user_presence;
CREATE POLICY "Users delete own presence"
    ON public.campus_user_presence FOR DELETE
    TO authenticated
    USING (public.is_current_campus_user(user_id));

-- Upserts caller's online/offline status using server UTC clock and respecting
-- campusprofile.is_online_status_visible privacy setting.
CREATE OR REPLACE FUNCTION public.upsert_user_presence(
    p_user_id TEXT,
    p_is_online BOOLEAN
)
RETURNS VOID
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_clean_id TEXT := LOWER(BTRIM(COALESCE(p_user_id, '')));
    v_now_ms BIGINT := (extract(epoch from timezone('utc'::text, now())) * 1000)::bigint;
    v_visible BOOLEAN := true;
    v_effective_online BOOLEAN;
    v_effective_seen BIGINT;
BEGIN
    IF v_uid IS NULL OR v_clean_id = '' THEN
        RETURN;
    END IF;
    IF NOT public.is_current_campus_user(v_clean_id) THEN
        RAISE EXCEPTION 'Not authorized to update presence for %', v_clean_id
            USING ERRCODE = '42501';
    END IF;

    SELECT COALESCE(cp.is_online_status_visible, true)
    INTO v_visible
    FROM public.campusprofile AS cp
    WHERE cp.user_id = v_uid
    LIMIT 1;

    IF NOT COALESCE(v_visible, true) THEN
        v_effective_online := false;
        v_effective_seen := 0;
    ELSE
        v_effective_online := COALESCE(p_is_online, false);
        v_effective_seen := v_now_ms;
    END IF;

    INSERT INTO public.campus_user_presence (
        user_id,
        auth_user_id,
        is_online,
        last_seen_epoch_ms,
        updated_at
    )
    VALUES (
        v_clean_id,
        v_uid,
        v_effective_online,
        v_effective_seen,
        timezone('utc'::text, now())
    )
    ON CONFLICT (user_id) DO UPDATE
    SET auth_user_id = v_uid,
        is_online = EXCLUDED.is_online,
        last_seen_epoch_ms = CASE
            WHEN EXCLUDED.last_seen_epoch_ms = 0 THEN 0
            ELSE GREATEST(public.campus_user_presence.last_seen_epoch_ms, EXCLUDED.last_seen_epoch_ms)
        END,
        updated_at = timezone('utc'::text, now());
END;
$$;

REVOKE ALL ON FUNCTION public.upsert_user_presence(TEXT, BOOLEAN) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.upsert_user_presence(TEXT, BOOLEAN) TO authenticated;

-- Resolves real online status & last_seen_epoch_ms for requested peer IDs
-- (supports student_id, university_email, or auth user_id UUID) with 75s TTL.
CREATE OR REPLACE FUNCTION public.get_users_presence(p_user_ids TEXT[])
RETURNS TABLE (
    requested_id TEXT,
    is_online BOOLEAN,
    last_seen_epoch_ms BIGINT,
    server_now_ms BIGINT
)
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_now_ms BIGINT := (extract(epoch from timezone('utc'::text, now())) * 1000)::bigint;
BEGIN
    IF v_uid IS NULL OR p_user_ids IS NULL OR array_length(p_user_ids, 1) IS NULL THEN
        RETURN;
    END IF;

    RETURN QUERY
    WITH req AS (
        SELECT DISTINCT BTRIM(u) AS orig_id, LOWER(BTRIM(u)) AS norm_id
        FROM unnest(p_user_ids) AS u
        WHERE BTRIM(COALESCE(u, '')) <> ''
        LIMIT 200
    ),
    matched_profiles AS (
        SELECT
            req.orig_id,
            req.norm_id,
            cp.user_id AS cp_uid,
            COALESCE(cp.is_online_status_visible, true) AS visible
        FROM req
        LEFT JOIN public.campusprofile AS cp
          ON LOWER(COALESCE(cp.student_id, '')) = req.norm_id
          OR LOWER(COALESCE(cp.university_email, '')) = req.norm_id
          OR cp.user_id::text = req.norm_id
    ),
    resolved AS (
        SELECT
            mp.orig_id,
            mp.visible,
            COALESCE(up_direct.is_online, up_auth.is_online, false) AS raw_online,
            COALESCE(up_direct.last_seen_epoch_ms, up_auth.last_seen_epoch_ms, 0) AS raw_seen
        FROM matched_profiles AS mp
        LEFT JOIN public.campus_user_presence AS up_direct
          ON up_direct.user_id = mp.norm_id
        LEFT JOIN LATERAL (
            SELECT p2.is_online, p2.last_seen_epoch_ms
            FROM public.campus_user_presence AS p2
            WHERE mp.cp_uid IS NOT NULL
              AND p2.auth_user_id = mp.cp_uid
            ORDER BY p2.last_seen_epoch_ms DESC
            LIMIT 1
        ) AS up_auth ON true
    )
    SELECT
        resolved.orig_id AS requested_id,
        CASE
            WHEN NOT resolved.visible THEN false
            WHEN resolved.raw_online AND resolved.raw_seen >= (v_now_ms - 75000) THEN true
            ELSE false
        END AS is_online,
        CASE
            WHEN NOT resolved.visible THEN 0::bigint
            ELSE resolved.raw_seen
        END AS last_seen_epoch_ms,
        v_now_ms AS server_now_ms
    FROM resolved;
END;
$$;

REVOKE ALL ON FUNCTION public.get_users_presence(TEXT[]) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.get_users_presence(TEXT[]) TO authenticated;

ALTER TABLE public.campus_user_presence REPLICA IDENTITY FULL;
DO $$
BEGIN
    ALTER PUBLICATION supabase_realtime ADD TABLE public.campus_user_presence;
EXCEPTION
    WHEN duplicate_object THEN NULL;
    WHEN undefined_object THEN NULL;
END $$;
