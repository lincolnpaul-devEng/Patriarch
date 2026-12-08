-- Harden onboarding_preferences matching & indexing for Campus Marketplace notifications
CREATE INDEX IF NOT EXISTS idx_campusprofile_onboarding_preferences_gin
    ON public.campusprofile USING gin (onboarding_preferences jsonb_path_ops);

CREATE OR REPLACE FUNCTION public.notify_market_interest_matches(
    p_item_id TEXT,
    p_title TEXT,
    p_category TEXT DEFAULT '',
    p_price DOUBLE PRECISION DEFAULT 0,
    p_currency TEXT DEFAULT 'KES',
    p_image_url TEXT DEFAULT NULL,
    p_is_update BOOLEAN DEFAULT false
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_actor_name TEXT;
    v_keys TEXT[];
    v_item_id TEXT := nullif(trim(p_item_id), '');
    v_title TEXT := coalesce(nullif(trim(p_title), ''), 'Campus listing');
    v_category TEXT := coalesce(nullif(trim(p_category), ''), '');
    v_currency TEXT := coalesce(nullif(trim(p_currency), ''), 'KES');
    v_now_ms BIGINT := (extract(epoch from timezone('utc'::text, now())) * 1000)::bigint;
    v_inserted INT := 0;
    v_haystack TEXT;
BEGIN
    IF v_uid IS NULL THEN
        RAISE EXCEPTION 'Sign in required' USING ERRCODE = '42501';
    END IF;
    IF v_item_id IS NULL THEN
        RAISE EXCEPTION 'item_id is required' USING ERRCODE = '22023';
    END IF;

    SELECT coalesce(nullif(trim(full_name), ''), 'Campus seller')
    INTO v_actor_name
    FROM public.campusprofile
    WHERE user_id = v_uid;

    v_keys := public.current_campus_identity_keys();
    v_haystack := lower(v_title || ' ' || v_category);

    WITH matched AS (
        SELECT DISTINCT i.user_id::text AS recipient_id, i.query_term
        FROM public.campus_market_search_interests i
        JOIN public.campusprofile p ON p.user_id = i.user_id
        WHERE i.user_id IS DISTINCT FROM v_uid
          AND i.last_searched_at >= (timezone('utc'::text, now()) - interval '90 days')
          AND COALESCE(p.notifications_enabled, true) = true
          AND COALESCE((p.onboarding_preferences ->> 'pushNotificationsOptIn')::boolean, true) = true
          AND (
              position(i.query_term in v_haystack) > 0
              OR (i.category <> '' AND lower(i.category) = lower(v_category))
          )
        UNION
        -- Also match onboarding favorite categories when personalized consent and push opt-in are granted.
        SELECT p.user_id::text AS recipient_id, fav AS query_term
        FROM public.campusprofile p
        CROSS JOIN LATERAL jsonb_array_elements_text(
            CASE
                WHEN jsonb_typeof(p.onboarding_preferences -> 'favoriteCategories') = 'array'
                    THEN p.onboarding_preferences -> 'favoriteCategories'
                ELSE '[]'::jsonb
            END
        ) AS fav
        WHERE p.user_id IS DISTINCT FROM v_uid
          AND COALESCE((p.onboarding_preferences ->> 'personalizedNewsConsent')::boolean, false) = true
          AND COALESCE((p.onboarding_preferences ->> 'pushNotificationsOptIn')::boolean, true) = true
          AND COALESCE(p.notifications_enabled, true) = true
          AND length(trim(fav)) >= 2
          AND (
              position(lower(trim(fav)) in v_haystack) > 0
              OR lower(trim(fav)) = lower(v_category)
          )
    ),
    deduped AS (
        SELECT DISTINCT recipient_id
        FROM matched
        WHERE recipient_id IS NOT NULL
          AND length(trim(recipient_id)) > 0
          AND lower(trim(recipient_id)) <> ALL (v_keys)
    )
    INSERT INTO public.campus_notifications (
        id, recipient_user_id, actor_user_id, actor_name, type, title, body,
        thread_id, payload_json, is_read, created_at_epoch_ms
    )
    SELECT
        'notif_' || gen_random_uuid()::text,
        d.recipient_id,
        v_uid::text,
        v_actor_name,
        'MARKET_LISTING',
        CASE WHEN p_is_update THEN 'Market update' ELSE 'New on Campus Market' END,
        CASE
            WHEN p_is_update THEN
                v_actor_name || ' updated "' || v_title || '" · ' || v_currency || ' ' ||
                trim(to_char(coalesce(p_price, 0), 'FM999999990.00'))
            ELSE
                '"' || v_title || '" just listed · ' || v_currency || ' ' ||
                trim(to_char(coalesce(p_price, 0), 'FM999999990.00')) ||
                CASE WHEN v_category <> '' THEN ' · ' || v_category ELSE '' END
        END,
        v_item_id,
        jsonb_build_object(
            'item_id', v_item_id,
            'title', v_title,
            'category', v_category,
            'price', coalesce(p_price, 0),
            'currency', v_currency,
            'image_url', p_image_url,
            'is_update', coalesce(p_is_update, false)
        ),
        false,
        v_now_ms
    FROM deduped d;

    GET DIAGNOSTICS v_inserted = ROW_COUNT;
    RETURN jsonb_build_object('notified', v_inserted, 'item_id', v_item_id);
END;
$$;

REVOKE ALL ON FUNCTION public.notify_market_interest_matches(TEXT, TEXT, TEXT, DOUBLE PRECISION, TEXT, TEXT, BOOLEAN) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.notify_market_interest_matches(TEXT, TEXT, TEXT, DOUBLE PRECISION, TEXT, TEXT, BOOLEAN) TO authenticated;
