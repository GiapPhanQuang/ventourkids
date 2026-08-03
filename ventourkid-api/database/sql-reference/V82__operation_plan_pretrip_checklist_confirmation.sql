-- Mobile pre-trip checklist confirmation before guides/teachers open itinerary tracking.
-- Tick/note state is stored inside operation_plans.prep_tasks JSONB items.

ALTER TABLE IF EXISTS public.operation_plans
    ADD COLUMN IF NOT EXISTS pretrip_checklist_confirmed_at timestamptz,
    ADD COLUMN IF NOT EXISTS pretrip_checklist_confirmed_by uuid;

COMMENT ON COLUMN public.operation_plans.pretrip_checklist_confirmed_at IS
    'Mobile pre-trip checklist confirmation timestamp before itinerary tracking starts.';

COMMENT ON COLUMN public.operation_plans.pretrip_checklist_confirmed_by IS
    'Account that confirmed the mobile pre-trip checklist.';
