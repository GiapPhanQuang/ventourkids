-- Manual Supabase patch for named attendance sessions.
-- Run in Supabase SQL Editor. The API is backward-compatible if this column is absent.

ALTER TABLE public.attendance_sessions
  ADD COLUMN IF NOT EXISTS session_name varchar(120);

COMMENT ON COLUMN public.attendance_sessions.session_name
  IS 'Operator-provided display name for an attendance session at a checkpoint.';
