-- Separate the teacher's mandatory vehicle inspection from boarding attendance.
-- Apply to the runtime database before deploying this API version.
ALTER TABLE public.operation_plan_items
    DROP CONSTRAINT IF EXISTS operation_plan_items_kind_chk;

ALTER TABLE public.operation_plan_items
    ADD CONSTRAINT operation_plan_items_kind_chk
    CHECK (item_kind IN ('ATTENDANCE', 'LIVESTREAM', 'VEHICLE_INSPECTION'));

COMMENT ON COLUMN public.operation_plan_items.item_kind IS
    'ATTENDANCE, LIVESTREAM, or VEHICLE_INSPECTION (required per vehicle at PICKUP before boarding).';
