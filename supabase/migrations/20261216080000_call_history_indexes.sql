-- ==============================================================================
-- Composite indexes for WhatsApp-style Recent Calls tab & in-chat call logs
-- ==============================================================================

CREATE INDEX IF NOT EXISTS idx_campus_call_sessions_caller_created
    ON public.campus_call_sessions(caller_id, created_at_epoch_ms DESC);

CREATE INDEX IF NOT EXISTS idx_campus_call_sessions_callee_created
    ON public.campus_call_sessions(callee_id, created_at_epoch_ms DESC);

CREATE INDEX IF NOT EXISTS idx_campus_call_sessions_channel_created
    ON public.campus_call_sessions(channel_id, created_at_epoch_ms DESC);
