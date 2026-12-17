-- ==============================================================================
-- Multi-device FCM push tokens for incoming background/locked VoIP calls
-- ==============================================================================

ALTER TABLE public.campus_device_push_tokens
    ADD COLUMN IF NOT EXISTS device_id TEXT NOT NULL DEFAULT 'default';

ALTER TABLE public.campus_device_push_tokens
    ADD COLUMN IF NOT EXISTS platform TEXT NOT NULL DEFAULT 'android';

DO $$
DECLARE
    pk_name TEXT;
BEGIN
    SELECT conname INTO pk_name
    FROM pg_constraint
    WHERE conrelid = 'public.campus_device_push_tokens'::regclass
      AND contype = 'p'
    LIMIT 1;

    IF pk_name IS NOT NULL THEN
        EXECUTE format(
            'ALTER TABLE public.campus_device_push_tokens DROP CONSTRAINT %I',
            pk_name
        );
    END IF;
END $$;

ALTER TABLE public.campus_device_push_tokens
    ADD PRIMARY KEY (user_id, fcm_token);

CREATE INDEX IF NOT EXISTS idx_campus_device_push_tokens_user_id
    ON public.campus_device_push_tokens(user_id);

DROP POLICY IF EXISTS "Own push token" ON public.campus_device_push_tokens;
CREATE POLICY "Own push token"
    ON public.campus_device_push_tokens
    FOR ALL
    TO authenticated
    USING (public.is_current_campus_user(user_id))
    WITH CHECK (public.is_current_campus_user(user_id));
