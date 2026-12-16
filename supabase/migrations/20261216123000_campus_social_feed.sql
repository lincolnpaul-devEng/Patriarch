-- =============================================================================
-- Campus Social Feed: posts, likes, reposts, replies, and creator follows
-- Supports For You / Following streams, quote posts, live engagement counts,
-- and creator profile stats backed by authenticated Supabase RLS and RPCs.
-- =============================================================================

CREATE TABLE IF NOT EXISTS public.campus_feed_posts (
    id TEXT PRIMARY KEY,
    author_id TEXT NOT NULL,
    author_name TEXT NOT NULL DEFAULT '',
    author_handle TEXT NOT NULL DEFAULT '',
    author_avatar_url TEXT,
    body TEXT NOT NULL DEFAULT '',
    image_url TEXT,
    music_tag TEXT,
    audience TEXT NOT NULL DEFAULT 'EVERYONE',
    quoted_post_id TEXT REFERENCES public.campus_feed_posts(id) ON DELETE SET NULL,
    quoted_author_name TEXT,
    quoted_body TEXT,
    quoted_image_url TEXT,
    like_count INTEGER NOT NULL DEFAULT 0,
    reply_count INTEGER NOT NULL DEFAULT 0,
    repost_count INTEGER NOT NULL DEFAULT 0,
    created_at_epoch_ms BIGINT NOT NULL DEFAULT ((extract(epoch from timezone('utc'::text, now())) * 1000)::bigint),
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    CONSTRAINT campus_feed_posts_body_length CHECK (char_length(body) <= 500),
    CONSTRAINT campus_feed_posts_audience_check CHECK (audience IN ('EVERYONE', 'FOLLOWERS'))
);

CREATE INDEX IF NOT EXISTS idx_campus_feed_posts_created_desc
    ON public.campus_feed_posts(created_at_epoch_ms DESC);

CREATE INDEX IF NOT EXISTS idx_campus_feed_posts_author_created
    ON public.campus_feed_posts(LOWER(author_id), created_at_epoch_ms DESC);

CREATE TABLE IF NOT EXISTS public.campus_feed_likes (
    post_id TEXT NOT NULL REFERENCES public.campus_feed_posts(id) ON DELETE CASCADE,
    user_id TEXT NOT NULL,
    created_at_epoch_ms BIGINT NOT NULL DEFAULT ((extract(epoch from timezone('utc'::text, now())) * 1000)::bigint),
    PRIMARY KEY (post_id, user_id)
);

CREATE INDEX IF NOT EXISTS idx_campus_feed_likes_user
    ON public.campus_feed_likes(LOWER(user_id));

CREATE TABLE IF NOT EXISTS public.campus_feed_reposts (
    post_id TEXT NOT NULL REFERENCES public.campus_feed_posts(id) ON DELETE CASCADE,
    user_id TEXT NOT NULL,
    created_at_epoch_ms BIGINT NOT NULL DEFAULT ((extract(epoch from timezone('utc'::text, now())) * 1000)::bigint),
    PRIMARY KEY (post_id, user_id)
);

CREATE INDEX IF NOT EXISTS idx_campus_feed_reposts_user
    ON public.campus_feed_reposts(LOWER(user_id));

CREATE TABLE IF NOT EXISTS public.campus_feed_replies (
    id TEXT PRIMARY KEY,
    post_id TEXT NOT NULL REFERENCES public.campus_feed_posts(id) ON DELETE CASCADE,
    author_id TEXT NOT NULL,
    author_name TEXT NOT NULL DEFAULT '',
    author_avatar_url TEXT,
    body TEXT NOT NULL,
    image_url TEXT,
    created_at_epoch_ms BIGINT NOT NULL DEFAULT ((extract(epoch from timezone('utc'::text, now())) * 1000)::bigint),
    CONSTRAINT campus_feed_replies_body_length CHECK (char_length(body) <= 500)
);

CREATE INDEX IF NOT EXISTS idx_campus_feed_replies_post_created
    ON public.campus_feed_replies(post_id, created_at_epoch_ms ASC);

CREATE TABLE IF NOT EXISTS public.campus_user_follows (
    follower_id TEXT NOT NULL,
    following_id TEXT NOT NULL,
    created_at_epoch_ms BIGINT NOT NULL DEFAULT ((extract(epoch from timezone('utc'::text, now())) * 1000)::bigint),
    PRIMARY KEY (follower_id, following_id)
);

CREATE INDEX IF NOT EXISTS idx_campus_user_follows_following
    ON public.campus_user_follows(LOWER(following_id));

-- Row-Level Security
ALTER TABLE public.campus_feed_posts ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.campus_feed_likes ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.campus_feed_reposts ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.campus_feed_replies ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.campus_user_follows ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "Authenticated read feed posts" ON public.campus_feed_posts;
CREATE POLICY "Authenticated read feed posts"
    ON public.campus_feed_posts FOR SELECT TO authenticated USING (true);

DROP POLICY IF EXISTS "Author insert feed posts" ON public.campus_feed_posts;
CREATE POLICY "Author insert feed posts"
    ON public.campus_feed_posts FOR INSERT TO authenticated
    WITH CHECK (public.is_current_campus_user(author_id));

DROP POLICY IF EXISTS "Author update feed posts" ON public.campus_feed_posts;
CREATE POLICY "Author update feed posts"
    ON public.campus_feed_posts FOR UPDATE TO authenticated
    USING (public.is_current_campus_user(author_id))
    WITH CHECK (public.is_current_campus_user(author_id));

DROP POLICY IF EXISTS "Author delete feed posts" ON public.campus_feed_posts;
CREATE POLICY "Author delete feed posts"
    ON public.campus_feed_posts FOR DELETE TO authenticated
    USING (public.is_current_campus_user(author_id));

DROP POLICY IF EXISTS "Authenticated read feed likes" ON public.campus_feed_likes;
CREATE POLICY "Authenticated read feed likes"
    ON public.campus_feed_likes FOR SELECT TO authenticated USING (true);

DROP POLICY IF EXISTS "Own feed likes" ON public.campus_feed_likes;
CREATE POLICY "Own feed likes"
    ON public.campus_feed_likes FOR ALL TO authenticated
    USING (public.is_current_campus_user(user_id))
    WITH CHECK (public.is_current_campus_user(user_id));

DROP POLICY IF EXISTS "Authenticated read feed reposts" ON public.campus_feed_reposts;
CREATE POLICY "Authenticated read feed reposts"
    ON public.campus_feed_reposts FOR SELECT TO authenticated USING (true);

DROP POLICY IF EXISTS "Own feed reposts" ON public.campus_feed_reposts;
CREATE POLICY "Own feed reposts"
    ON public.campus_feed_reposts FOR ALL TO authenticated
    USING (public.is_current_campus_user(user_id))
    WITH CHECK (public.is_current_campus_user(user_id));

DROP POLICY IF EXISTS "Authenticated read feed replies" ON public.campus_feed_replies;
CREATE POLICY "Authenticated read feed replies"
    ON public.campus_feed_replies FOR SELECT TO authenticated USING (true);

DROP POLICY IF EXISTS "Own feed replies" ON public.campus_feed_replies;
CREATE POLICY "Own feed replies"
    ON public.campus_feed_replies FOR ALL TO authenticated
    USING (public.is_current_campus_user(author_id))
    WITH CHECK (public.is_current_campus_user(author_id));

DROP POLICY IF EXISTS "Authenticated read user follows" ON public.campus_user_follows;
CREATE POLICY "Authenticated read user follows"
    ON public.campus_user_follows FOR SELECT TO authenticated USING (true);

DROP POLICY IF EXISTS "Own user follows" ON public.campus_user_follows;
CREATE POLICY "Own user follows"
    ON public.campus_user_follows FOR ALL TO authenticated
    USING (public.is_current_campus_user(follower_id))
    WITH CHECK (public.is_current_campus_user(follower_id));

-- Atomic engagement RPCs ------------------------------------------------------
CREATE OR REPLACE FUNCTION public.toggle_feed_post_like(
    p_post_id TEXT,
    p_user_id TEXT
)
RETURNS TABLE (
    is_liked BOOLEAN,
    like_count INTEGER
)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_clean_user TEXT := LOWER(BTRIM(COALESCE(p_user_id, '')));
    v_now_ms BIGINT := (extract(epoch from timezone('utc'::text, now())) * 1000)::bigint;
    v_exists BOOLEAN;
    v_count INTEGER;
BEGIN
    IF v_uid IS NULL OR v_clean_user = '' OR NOT public.is_current_campus_user(v_clean_user) THEN
        RAISE EXCEPTION 'Authentication required' USING ERRCODE = '42501';
    END IF;

    SELECT EXISTS (
        SELECT 1 FROM public.campus_feed_likes AS l
        WHERE l.post_id = p_post_id AND LOWER(l.user_id) = v_clean_user
    ) INTO v_exists;

    IF v_exists THEN
        DELETE FROM public.campus_feed_likes AS l
        WHERE l.post_id = p_post_id AND LOWER(l.user_id) = v_clean_user;
    ELSE
        INSERT INTO public.campus_feed_likes (post_id, user_id, created_at_epoch_ms)
        VALUES (p_post_id, v_clean_user, v_now_ms)
        ON CONFLICT (post_id, user_id) DO NOTHING;
    END IF;

    SELECT COUNT(*)::integer
    INTO v_count
    FROM public.campus_feed_likes AS l
    WHERE l.post_id = p_post_id;

    UPDATE public.campus_feed_posts
    SET like_count = v_count
    WHERE id = p_post_id;

    RETURN QUERY SELECT (NOT v_exists) AS is_liked, v_count AS like_count;
END;
$$;

REVOKE ALL ON FUNCTION public.toggle_feed_post_like(TEXT, TEXT) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.toggle_feed_post_like(TEXT, TEXT) TO authenticated;

CREATE OR REPLACE FUNCTION public.toggle_feed_post_repost(
    p_post_id TEXT,
    p_user_id TEXT
)
RETURNS TABLE (
    is_reposted BOOLEAN,
    repost_count INTEGER
)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_clean_user TEXT := LOWER(BTRIM(COALESCE(p_user_id, '')));
    v_now_ms BIGINT := (extract(epoch from timezone('utc'::text, now())) * 1000)::bigint;
    v_exists BOOLEAN;
    v_count INTEGER;
BEGIN
    IF v_uid IS NULL OR v_clean_user = '' OR NOT public.is_current_campus_user(v_clean_user) THEN
        RAISE EXCEPTION 'Authentication required' USING ERRCODE = '42501';
    END IF;

    SELECT EXISTS (
        SELECT 1 FROM public.campus_feed_reposts AS r
        WHERE r.post_id = p_post_id AND LOWER(r.user_id) = v_clean_user
    ) INTO v_exists;

    IF v_exists THEN
        DELETE FROM public.campus_feed_reposts AS r
        WHERE r.post_id = p_post_id AND LOWER(r.user_id) = v_clean_user;
    ELSE
        INSERT INTO public.campus_feed_reposts (post_id, user_id, created_at_epoch_ms)
        VALUES (p_post_id, v_clean_user, v_now_ms)
        ON CONFLICT (post_id, user_id) DO NOTHING;
    END IF;

    SELECT COUNT(*)::integer
    INTO v_count
    FROM public.campus_feed_reposts AS r
    WHERE r.post_id = p_post_id;

    UPDATE public.campus_feed_posts
    SET repost_count = v_count
    WHERE id = p_post_id;

    RETURN QUERY SELECT (NOT v_exists) AS is_reposted, v_count AS repost_count;
END;
$$;

REVOKE ALL ON FUNCTION public.toggle_feed_post_repost(TEXT, TEXT) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.toggle_feed_post_repost(TEXT, TEXT) TO authenticated;

CREATE OR REPLACE FUNCTION public.add_feed_post_reply(
    p_reply_id TEXT,
    p_post_id TEXT,
    p_author_id TEXT,
    p_author_name TEXT,
    p_author_avatar_url TEXT DEFAULT NULL,
    p_body TEXT DEFAULT '',
    p_image_url TEXT DEFAULT NULL
)
RETURNS INTEGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_clean_author TEXT := BTRIM(COALESCE(p_author_id, ''));
    v_clean_body TEXT := BTRIM(COALESCE(p_body, ''));
    v_now_ms BIGINT := (extract(epoch from timezone('utc'::text, now())) * 1000)::bigint;
    v_count INTEGER;
BEGIN
    IF v_uid IS NULL OR v_clean_author = '' OR NOT public.is_current_campus_user(v_clean_author) THEN
        RAISE EXCEPTION 'Authentication required' USING ERRCODE = '42501';
    END IF;
    IF v_clean_body = '' AND NULLIF(BTRIM(COALESCE(p_image_url, '')), '') IS NULL THEN
        RAISE EXCEPTION 'Reply body or image is required' USING ERRCODE = '22023';
    END IF;

    INSERT INTO public.campus_feed_replies (
        id,
        post_id,
        author_id,
        author_name,
        author_avatar_url,
        body,
        image_url,
        created_at_epoch_ms
    )
    VALUES (
        COALESCE(NULLIF(BTRIM(p_reply_id), ''), gen_random_uuid()::text),
        p_post_id,
        v_clean_author,
        COALESCE(NULLIF(BTRIM(p_author_name), ''), ''),
        NULLIF(BTRIM(COALESCE(p_author_avatar_url, '')), ''),
        v_clean_body,
        NULLIF(BTRIM(COALESCE(p_image_url, '')), ''),
        v_now_ms
    )
    ON CONFLICT (id) DO NOTHING;

    SELECT COUNT(*)::integer
    INTO v_count
    FROM public.campus_feed_replies AS r
    WHERE r.post_id = p_post_id;

    UPDATE public.campus_feed_posts
    SET reply_count = v_count
    WHERE id = p_post_id;

    RETURN v_count;
END;
$$;

REVOKE ALL ON FUNCTION public.add_feed_post_reply(TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.add_feed_post_reply(TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT) TO authenticated;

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
    IF v_follower = v_following THEN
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

REVOKE ALL ON FUNCTION public.toggle_campus_follow(TEXT, TEXT) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.toggle_campus_follow(TEXT, TEXT) TO authenticated;

ALTER TABLE public.campus_feed_posts REPLICA IDENTITY FULL;
DO $$
BEGIN
    ALTER PUBLICATION supabase_realtime ADD TABLE public.campus_feed_posts;
EXCEPTION
    WHEN duplicate_object THEN NULL;
    WHEN undefined_object THEN NULL;
END $$;
