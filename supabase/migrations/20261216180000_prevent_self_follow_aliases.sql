-- =============================================================================
-- Prevent self-follow across all identity aliases (student_id, university_email, user_id)
-- =============================================================================

-- 1. Clean up any existing self-follow rows where follower and following map to the same user
DELETE FROM public.campus_user_follows AS f
WHERE LOWER(BTRIM(f.follower_id)) = LOWER(BTRIM(f.following_id))
   OR EXISTS (
        SELECT 1
        FROM public.campusprofile AS p
        WHERE (
            LOWER(p.user_id::text) = LOWER(BTRIM(f.follower_id))
            OR LOWER(COALESCE(p.student_id, '')) = LOWER(BTRIM(f.follower_id))
            OR LOWER(COALESCE(p.university_email, '')) = LOWER(BTRIM(f.follower_id))
        )
          AND (
            LOWER(p.user_id::text) = LOWER(BTRIM(f.following_id))
            OR LOWER(COALESCE(p.student_id, '')) = LOWER(BTRIM(f.following_id))
            OR LOWER(COALESCE(p.university_email, '')) = LOWER(BTRIM(f.following_id))
        )
    );

-- 2. Enforce non-self-follow at RLS level
DROP POLICY IF EXISTS "Own user follows" ON public.campus_user_follows;
CREATE POLICY "Own user follows"
    ON public.campus_user_follows
    FOR ALL
    TO authenticated
    USING (public.is_current_campus_user(follower_id))
    WITH CHECK (
        public.is_current_campus_user(follower_id)
        AND NOT public.is_current_campus_user(following_id)
    );

-- 3. Enforce non-self-follow across all aliases inside toggle_campus_follow RPC
CREATE OR REPLACE FUNCTION public.toggle_campus_follow(
    p_follower_id TEXT,
    p_following_id TEXT
)
RETURNS TABLE (
    is_following BOOLEAN,
    follower_count INTEGER
)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_follower TEXT := LOWER(BTRIM(COALESCE(p_follower_id, '')));
    v_following TEXT := LOWER(BTRIM(COALESCE(p_following_id, '')));
    v_now_ms BIGINT := (extract(epoch from timezone('utc'::text, now())) * 1000)::bigint;
    v_exists BOOLEAN;
    v_count INTEGER;
BEGIN
    IF v_uid IS NULL OR v_follower = '' OR v_following = '' OR NOT public.is_current_campus_user(v_follower) THEN
        RAISE EXCEPTION 'Authentication required' USING ERRCODE = '42501';
    END IF;

    IF v_follower = v_following OR public.is_current_campus_user(v_following) THEN
        DELETE FROM public.campus_user_follows AS f
        WHERE LOWER(f.follower_id) = v_follower
          AND LOWER(f.following_id) = v_following;

        SELECT COUNT(*)::integer
        INTO v_count
        FROM public.campus_user_follows AS f
        WHERE LOWER(f.following_id) = v_following;

        RETURN QUERY SELECT false AS is_following, v_count AS follower_count;
        RETURN;
    END IF;

    SELECT EXISTS (
        SELECT 1 FROM public.campus_user_follows AS f
        WHERE LOWER(f.follower_id) = v_follower AND LOWER(f.following_id) = v_following
    ) INTO v_exists;

    IF v_exists THEN
        DELETE FROM public.campus_user_follows AS f
        WHERE LOWER(f.follower_id) = v_follower AND LOWER(f.following_id) = v_following;
    ELSE
        INSERT INTO public.campus_user_follows (follower_id, following_id, created_at_epoch_ms)
        VALUES (v_follower, v_following, v_now_ms)
        ON CONFLICT (follower_id, following_id) DO NOTHING;
    END IF;

    SELECT COUNT(*)::integer
    INTO v_count
    FROM public.campus_user_follows AS f
    WHERE LOWER(f.following_id) = v_following;

    RETURN QUERY SELECT (NOT v_exists) AS is_following, v_count AS follower_count;
END;
$$;
