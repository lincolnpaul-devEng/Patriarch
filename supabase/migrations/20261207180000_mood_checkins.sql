-- ==============================================================================
-- Migration: 20261207180000_mood_checkins.sql
-- Persists student Mood Tracker check-ins in Supabase with owner-scoped RLS.
-- ==============================================================================

CREATE TABLE IF NOT EXISTS public.campus_mood_checkins (
    id TEXT PRIMARY KEY,
    user_id TEXT NOT NULL,
    auth_uid UUID NOT NULL DEFAULT auth.uid(),
    score REAL NOT NULL CHECK (score >= 0.0 AND score <= 1.0),
    label TEXT NOT NULL,
    source TEXT NOT NULL,
    created_at_epoch_ms BIGINT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_campus_mood_checkins_user_time
    ON public.campus_mood_checkins (user_id, created_at_epoch_ms DESC);

ALTER TABLE public.campus_mood_checkins ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "Users can view their own mood check-ins" ON public.campus_mood_checkins;
CREATE POLICY "Users can view their own mood check-ins"
    ON public.campus_mood_checkins
    FOR SELECT
    TO authenticated
    USING (auth.uid() = auth_uid);

DROP POLICY IF EXISTS "Users can insert their own mood check-ins" ON public.campus_mood_checkins;
CREATE POLICY "Users can insert their own mood check-ins"
    ON public.campus_mood_checkins
    FOR INSERT
    TO authenticated
    WITH CHECK (auth.uid() = auth_uid);

DROP POLICY IF EXISTS "Users can delete their own mood check-ins" ON public.campus_mood_checkins;
CREATE POLICY "Users can delete their own mood check-ins"
    ON public.campus_mood_checkins
    FOR DELETE
    TO authenticated
    USING (auth.uid() = auth_uid);
