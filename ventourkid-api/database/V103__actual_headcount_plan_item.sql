ALTER TABLE public.operation_plan_items
    DROP CONSTRAINT IF EXISTS operation_plan_items_kind_chk;

ALTER TABLE public.operation_plan_items
    ADD CONSTRAINT operation_plan_items_kind_chk
    CHECK (item_kind IN ('ATTENDANCE', 'LIVESTREAM', 'VEHICLE_INSPECTION', 'ACTUAL_HEADCOUNT'));

ALTER TABLE public.operation_plan_items
    ADD COLUMN IF NOT EXISTS actual_headcount_config jsonb NOT NULL DEFAULT '{}'::jsonb;
