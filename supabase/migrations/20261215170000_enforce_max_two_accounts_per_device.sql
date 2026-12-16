-- =============================================================================
-- Enforce maximum of 2 user accounts per physical device, with server-side
-- abuse flagging and blocking when a 3rd account login or new signup/add
-- attempt occurs on the same device.
-- =============================================================================

-- 1. Bound device-to-account registry (max 2 distinct user_ids per device_hash)
CREATE TABLE IF NOT EXISTS public.campus_device_accounts (
    device_hash TEXT NOT NULL,
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    email TEXT NOT NULL DEFAULT '',
    first_seen_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    last_seen_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    PRIMARY KEY (device_hash, user_id)
);

CREATE INDEX IF NOT EXISTS idx_campus_device_accounts_hash
    ON public.campus_device_accounts(device_hash);

CREATE INDEX IF NOT EXISTS idx_campus_device_accounts_user
    ON public.campus_device_accounts(user_id);

ALTER TABLE public.campus_device_accounts ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "Users read own device bindings" ON public.campus_device_accounts;
CREATE POLICY "Users read own device bindings"
    ON public.campus_device_accounts FOR SELECT
    TO authenticated
    USING (user_id = auth.uid());

-- 2. Audit log for flagged 3rd-account login / signup / add-profile attempts
CREATE TABLE IF NOT EXISTS public.campus_device_flags (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    device_hash TEXT NOT NULL,
    attempted_user_id UUID NULL,
    attempted_email TEXT NOT NULL DEFAULT '',
    attempt_type TEXT NOT NULL DEFAULT 'login',
    registered_account_count INTEGER NOT NULL DEFAULT 0,
    reason TEXT NOT NULL DEFAULT 'MAX_ACCOUNTS_PER_DEVICE_EXCEEDED',
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now())
);

CREATE INDEX IF NOT EXISTS idx_campus_device_flags_hash_ts
    ON public.campus_device_flags(device_hash, created_at DESC);

ALTER TABLE public.campus_device_flags ENABLE ROW LEVEL SECURITY;
-- No client SELECT/INSERT/UPDATE/DELETE policies on campus_device_flags:
-- only SECURITY DEFINER RPCs write to it.

-- 3a. Read-only status check (does NOT create a flag row)
CREATE OR REPLACE FUNCTION public.get_device_account_status(
    p_device_hash TEXT
)
RETURNS JSONB
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_hash TEXT := LOWER(BTRIM(COALESCE(p_device_hash, '')));
    v_count INTEGER := 0;
    v_flag_count INTEGER := 0;
BEGIN
    IF char_length(v_hash) < 16 THEN
        RAISE EXCEPTION 'Invalid device identifier' USING ERRCODE = '22023';
    END IF;

    SELECT COUNT(*)
    INTO v_count
    FROM public.campus_device_accounts AS da
    WHERE da.device_hash = v_hash;

    SELECT COUNT(*)
    INTO v_flag_count
    FROM public.campus_device_flags AS df
    WHERE df.device_hash = v_hash;

    RETURN jsonb_build_object(
        'account_count', v_count,
        'max_accounts', 2,
        'limit_reached', (v_count >= 2),
        'flagged', (v_flag_count > 0),
        'flag_count', v_flag_count
    );
END;
$$;

REVOKE ALL ON FUNCTION public.get_device_account_status(TEXT) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.get_device_account_status(TEXT) TO anon, authenticated;

-- 3b. Pre-auth eligibility check (flags + blocks 3rd-account attempts & signups)
CREATE OR REPLACE FUNCTION public.check_device_account_eligibility(
    p_device_hash TEXT,
    p_email TEXT DEFAULT NULL,
    p_attempt_type TEXT DEFAULT 'signup'
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_hash TEXT := LOWER(BTRIM(COALESCE(p_device_hash, '')));
    v_email TEXT := LOWER(BTRIM(COALESCE(p_email, '')));
    v_type TEXT := LOWER(BTRIM(COALESCE(NULLIF(p_attempt_type, ''), 'signup')));
    v_count INTEGER := 0;
    v_already_bound BOOLEAN := FALSE;
BEGIN
    IF char_length(v_hash) < 16 THEN
        RAISE EXCEPTION 'Invalid device identifier' USING ERRCODE = '22023';
    END IF;

    SELECT COUNT(*)
    INTO v_count
    FROM public.campus_device_accounts AS da
    WHERE da.device_hash = v_hash;

    IF v_type <> 'signup' THEN
        SELECT EXISTS (
            SELECT 1
            FROM public.campus_device_accounts AS da
            WHERE da.device_hash = v_hash
              AND (
                  (auth.uid() IS NOT NULL AND da.user_id = auth.uid())
                  OR (v_email <> '' AND LOWER(BTRIM(da.email)) = v_email)
              )
        )
        INTO v_already_bound;
    END IF;

    IF (v_type <> 'signup' AND v_already_bound) OR v_count < 2 THEN
        RETURN jsonb_build_object(
            'allowed', TRUE,
            'already_bound', v_already_bound,
            'flagged', FALSE,
            'account_count', v_count,
            'max_accounts', 2
        );
    END IF;

    INSERT INTO public.campus_device_flags (
        device_hash,
        attempted_user_id,
        attempted_email,
        attempt_type,
        registered_account_count,
        reason
    )
    VALUES (
        v_hash,
        auth.uid(),
        v_email,
        v_type,
        v_count,
        'MAX_ACCOUNTS_PER_DEVICE_EXCEEDED'
    );

    RETURN jsonb_build_object(
        'allowed', FALSE,
        'already_bound', FALSE,
        'flagged', TRUE,
        'account_count', v_count,
        'max_accounts', 2,
        'reason', 'MAX_ACCOUNTS_PER_DEVICE_EXCEEDED',
        'message', 'This device has reached the maximum of 2 accounts. This attempt has been flagged and blocked.'
    );
END;
$$;

REVOKE ALL ON FUNCTION public.check_device_account_eligibility(TEXT, TEXT, TEXT) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.check_device_account_eligibility(TEXT, TEXT, TEXT) TO anon, authenticated;

-- 3c. Atomic post-auth binding (enforces <= 2 user_ids per device with advisory lock)
CREATE OR REPLACE FUNCTION public.register_device_account_login(
    p_device_hash TEXT,
    p_attempt_type TEXT DEFAULT 'login'
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_hash TEXT := LOWER(BTRIM(COALESCE(p_device_hash, '')));
    v_type TEXT := LOWER(BTRIM(COALESCE(NULLIF(p_attempt_type, ''), 'login')));
    v_email TEXT := '';
    v_count INTEGER := 0;
    v_exists BOOLEAN := FALSE;
BEGIN
    IF v_uid IS NULL THEN
        RAISE EXCEPTION 'Authentication required' USING ERRCODE = '42501';
    END IF;
    IF char_length(v_hash) < 16 THEN
        RAISE EXCEPTION 'Invalid device identifier' USING ERRCODE = '22023';
    END IF;

    PERFORM pg_advisory_xact_lock(hashtext(v_hash));

    SELECT LOWER(BTRIM(COALESCE(u.email, '')))
    INTO v_email
    FROM auth.users AS u
    WHERE u.id = v_uid;

    SELECT EXISTS (
        SELECT 1
        FROM public.campus_device_accounts AS da
        WHERE da.device_hash = v_hash
          AND da.user_id = v_uid
    )
    INTO v_exists;

    SELECT COUNT(*)
    INTO v_count
    FROM public.campus_device_accounts AS da
    WHERE da.device_hash = v_hash;

    IF v_exists THEN
        UPDATE public.campus_device_accounts
        SET last_seen_at = timezone('utc'::text, now()),
            email = COALESCE(NULLIF(v_email, ''), email)
        WHERE device_hash = v_hash
          AND user_id = v_uid;

        RETURN jsonb_build_object(
            'allowed', TRUE,
            'already_bound', TRUE,
            'flagged', FALSE,
            'account_count', v_count,
            'max_accounts', 2
        );
    END IF;

    IF v_count < 2 THEN
        INSERT INTO public.campus_device_accounts (
            device_hash,
            user_id,
            email
        )
        VALUES (
            v_hash,
            v_uid,
            COALESCE(v_email, '')
        )
        ON CONFLICT (device_hash, user_id) DO UPDATE
        SET last_seen_at = timezone('utc'::text, now()),
            email = COALESCE(NULLIF(EXCLUDED.email, ''), public.campus_device_accounts.email);

        RETURN jsonb_build_object(
            'allowed', TRUE,
            'already_bound', FALSE,
            'flagged', FALSE,
            'account_count', v_count + 1,
            'max_accounts', 2
        );
    END IF;

    INSERT INTO public.campus_device_flags (
        device_hash,
        attempted_user_id,
        attempted_email,
        attempt_type,
        registered_account_count,
        reason
    )
    VALUES (
        v_hash,
        v_uid,
        COALESCE(v_email, ''),
        v_type,
        v_count,
        'MAX_ACCOUNTS_PER_DEVICE_EXCEEDED'
    );

    RETURN jsonb_build_object(
        'allowed', FALSE,
        'already_bound', FALSE,
        'flagged', TRUE,
        'account_count', v_count,
        'max_accounts', 2,
        'reason', 'MAX_ACCOUNTS_PER_DEVICE_EXCEEDED',
        'message', 'This device has reached the maximum of 2 accounts. Additional logins or sign-ups are flagged and blocked.'
    );
END;
$$;

REVOKE ALL ON FUNCTION public.register_device_account_login(TEXT, TEXT) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.register_device_account_login(TEXT, TEXT) TO authenticated;

-- 3d. Explicit abuse-flag logger for blocked client-side attempts (e.g. Add Profile)
CREATE OR REPLACE FUNCTION public.flag_device_account_attempt(
    p_device_hash TEXT,
    p_email TEXT DEFAULT NULL,
    p_attempt_type TEXT DEFAULT 'add_profile',
    p_reason TEXT DEFAULT 'MAX_ACCOUNTS_PER_DEVICE_EXCEEDED'
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_hash TEXT := LOWER(BTRIM(COALESCE(p_device_hash, '')));
    v_email TEXT := LOWER(BTRIM(COALESCE(p_email, '')));
    v_type TEXT := LOWER(BTRIM(COALESCE(NULLIF(p_attempt_type, ''), 'add_profile')));
    v_reason TEXT := COALESCE(NULLIF(BTRIM(p_reason), ''), 'MAX_ACCOUNTS_PER_DEVICE_EXCEEDED');
    v_count INTEGER := 0;
BEGIN
    IF char_length(v_hash) < 16 THEN
        RAISE EXCEPTION 'Invalid device identifier' USING ERRCODE = '22023';
    END IF;

    SELECT COUNT(*)
    INTO v_count
    FROM public.campus_device_accounts AS da
    WHERE da.device_hash = v_hash;

    INSERT INTO public.campus_device_flags (
        device_hash,
        attempted_user_id,
        attempted_email,
        attempt_type,
        registered_account_count,
        reason
    )
    VALUES (
        v_hash,
        auth.uid(),
        v_email,
        v_type,
        v_count,
        v_reason
    );

    RETURN jsonb_build_object(
        'flagged', TRUE,
        'account_count', v_count,
        'max_accounts', 2
    );
END;
$$;

REVOKE ALL ON FUNCTION public.flag_device_account_attempt(TEXT, TEXT, TEXT, TEXT) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.flag_device_account_attempt(TEXT, TEXT, TEXT, TEXT) TO anon, authenticated;
