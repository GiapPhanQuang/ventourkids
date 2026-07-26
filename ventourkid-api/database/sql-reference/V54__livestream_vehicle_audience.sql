-- V54 — Livestream multi-vehicle + audience scope (KTBMS-MEDIA-OPPLAN-001)
-- Chạy tay trên dev DB rồi RESTART BE (ddl-auto:none).

ALTER TABLE public.livestream_sessions
    ADD COLUMN IF NOT EXISTS operation_vehicle_id uuid,
    ADD COLUMN IF NOT EXISTS checkpoint_id uuid,
    ADD COLUMN IF NOT EXISTS audience_scope varchar(32) NOT NULL DEFAULT 'VEHICLE';

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'fk_ls_operation_vehicle'
    ) THEN
        ALTER TABLE public.livestream_sessions
            ADD CONSTRAINT fk_ls_operation_vehicle
                FOREIGN KEY (operation_vehicle_id) REFERENCES public.operation_vehicles(id);
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'fk_ls_checkpoint'
    ) THEN
        ALTER TABLE public.livestream_sessions
            ADD CONSTRAINT fk_ls_checkpoint
                FOREIGN KEY (checkpoint_id) REFERENCES public.operation_checkpoints(id);
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'ck_ls_audience_scope'
    ) THEN
        ALTER TABLE public.livestream_sessions
            ADD CONSTRAINT ck_ls_audience_scope
                CHECK (audience_scope IN ('VEHICLE', 'SELECTED_VEHICLES', 'TOUR'));
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uq_livestream_live_per_vehicle
    ON public.livestream_sessions (tour_id, operation_vehicle_id)
    WHERE status = 'LIVE' AND operation_vehicle_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_livestream_sessions_tour_status
    ON public.livestream_sessions (tour_id, status, started_at DESC);

CREATE INDEX IF NOT EXISTS idx_livestream_sessions_vehicle
    ON public.livestream_sessions (operation_vehicle_id, status);

CREATE TABLE IF NOT EXISTS public.livestream_session_audiences (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id uuid NOT NULL REFERENCES public.livestream_sessions(id) ON DELETE CASCADE,
    operation_vehicle_id uuid NOT NULL REFERENCES public.operation_vehicles(id),
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT uq_ls_audience_vehicle UNIQUE (session_id, operation_vehicle_id)
);

CREATE INDEX IF NOT EXISTS idx_ls_audience_session
    ON public.livestream_session_audiences (session_id);

COMMENT ON COLUMN public.livestream_sessions.operation_vehicle_id IS 'Xe/HDV đang phát sóng';
COMMENT ON COLUMN public.livestream_sessions.checkpoint_id IS 'Checkpoint tại thời điểm bắt đầu phiên';
COMMENT ON COLUMN public.livestream_sessions.audience_scope IS 'VEHICLE | SELECTED_VEHICLES | TOUR';
