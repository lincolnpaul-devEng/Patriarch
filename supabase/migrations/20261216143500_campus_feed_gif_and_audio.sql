-- =============================================================================
-- Campus Social Feed: GIF, Audio, and duration metadata for posts & replies
-- Keeps existing posts & replies compatible while enabling real GIPHY GIFs and
-- Cloudinary-backed voice notes / audio clips across posts, quotes, & replies.
-- =============================================================================

ALTER TABLE public.campus_feed_posts
    ADD COLUMN IF NOT EXISTS gif_url TEXT,
    ADD COLUMN IF NOT EXISTS audio_url TEXT,
    ADD COLUMN IF NOT EXISTS audio_duration_sec INTEGER;

ALTER TABLE public.campus_feed_replies
    ADD COLUMN IF NOT EXISTS gif_url TEXT,
    ADD COLUMN IF NOT EXISTS audio_url TEXT,
    ADD COLUMN IF NOT EXISTS audio_duration_sec INTEGER;

-- Drop old 7-argument signature so PostgREST has zero overload ambiguity
DROP FUNCTION IF EXISTS public.add_feed_post_reply(TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT);

CREATE OR REPLACE FUNCTION public.add_feed_post_reply(
    p_reply_id TEXT,
    p_post_id TEXT,
    p_author_id TEXT,
    p_author_name TEXT,
    p_author_avatar_url TEXT DEFAULT NULL,
    p_body TEXT DEFAULT '',
    p_image_url TEXT DEFAULT NULL,
    p_gif_url TEXT DEFAULT NULL,
    p_audio_url TEXT DEFAULT NULL,
    p_audio_duration_sec INTEGER DEFAULT NULL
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
    v_clean_image TEXT := NULLIF(BTRIM(COALESCE(p_image_url, '')), '');
    v_clean_gif TEXT := NULLIF(BTRIM(COALESCE(p_gif_url, '')), '');
    v_clean_audio TEXT := NULLIF(BTRIM(COALESCE(p_audio_url, '')), '');
    v_clean_duration INTEGER := CASE
        WHEN v_clean_audio IS NULL OR p_audio_duration_sec IS NULL THEN NULL
        ELSE GREATEST(0, p_audio_duration_sec)
    END;
    v_now_ms BIGINT := (extract(epoch from timezone('utc'::text, now())) * 1000)::bigint;
    v_count INTEGER;
BEGIN
    IF v_uid IS NULL OR v_clean_author = '' OR NOT public.is_current_campus_user(v_clean_author) THEN
        RAISE EXCEPTION 'Authentication required' USING ERRCODE = '42501';
    END IF;
    IF v_clean_body = '' AND v_clean_image IS NULL AND v_clean_gif IS NULL AND v_clean_audio IS NULL THEN
        RAISE EXCEPTION 'Reply body or media attachment is required' USING ERRCODE = '22023';
    END IF;

    INSERT INTO public.campus_feed_replies (
        id,
        post_id,
        author_id,
        author_name,
        author_avatar_url,
        body,
        image_url,
        gif_url,
        audio_url,
        audio_duration_sec,
        created_at_epoch_ms
    )
    VALUES (
        COALESCE(NULLIF(BTRIM(p_reply_id), ''), gen_random_uuid()::text),
        p_post_id,
        v_clean_author,
        COALESCE(NULLIF(BTRIM(p_author_name), ''), ''),
        NULLIF(BTRIM(COALESCE(p_author_avatar_url, '')), ''),
        v_clean_body,
        v_clean_image,
        v_clean_gif,
        v_clean_audio,
        v_clean_duration,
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

REVOKE ALL ON FUNCTION public.add_feed_post_reply(TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, INTEGER) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.add_feed_post_reply(TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, INTEGER) TO authenticated;
