-- Bind runtime attendance/livestream sessions to their operation-plan item.
-- Apply manually to Supabase, then restart the API (Hibernate ddl-auto:none).

ALTER TABLE public.operation_plan_items
    ADD COLUMN IF NOT EXISTS operation_vehicle_id uuid;

ALTER TABLE public.attendance_sessions
    ADD COLUMN IF NOT EXISTS operation_plan_item_id uuid;

ALTER TABLE public.livestream_sessions
    ADD COLUMN IF NOT EXISTS operation_plan_item_id uuid;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'fk_operation_plan_items_vehicle'
    ) THEN
        ALTER TABLE public.operation_plan_items
            ADD CONSTRAINT fk_operation_plan_items_vehicle
            FOREIGN KEY (operation_vehicle_id)
            REFERENCES public.operation_vehicles(id);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'fk_attendance_sessions_plan_item'
    ) THEN
        ALTER TABLE public.attendance_sessions
            ADD CONSTRAINT fk_attendance_sessions_plan_item
            FOREIGN KEY (operation_plan_item_id)
            REFERENCES public.operation_plan_items(id)
            ON DELETE RESTRICT;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'fk_livestream_sessions_plan_item'
    ) THEN
        ALTER TABLE public.livestream_sessions
            ADD CONSTRAINT fk_livestream_sessions_plan_item
            FOREIGN KEY (operation_plan_item_id)
            REFERENCES public.operation_plan_items(id)
            ON DELETE RESTRICT;
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_attendance_sessions_plan_item_status_vehicle
    ON public.attendance_sessions (operation_plan_item_id, status, operation_vehicle_id);

CREATE INDEX IF NOT EXISTS idx_livestream_sessions_plan_item_status
    ON public.livestream_sessions (operation_plan_item_id, status, started_at DESC);

CREATE INDEX IF NOT EXISTS idx_operation_plan_items_vehicle
    ON public.operation_plan_items (operation_vehicle_id);

COMMENT ON COLUMN public.operation_plan_items.operation_vehicle_id IS
    'Publishing vehicle for LIVESTREAM; null for per-vehicle ATTENDANCE items';
COMMENT ON COLUMN public.attendance_sessions.operation_plan_item_id IS
    'Planned ATTENDANCE item that authorized this runtime session; null only for legacy history';
COMMENT ON COLUMN public.livestream_sessions.operation_plan_item_id IS
    'Planned LIVESTREAM item that authorized this runtime session; null only for legacy history';
