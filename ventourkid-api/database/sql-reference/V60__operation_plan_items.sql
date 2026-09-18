-- Operational plan items: boarding ATTENDANCE (required per transfer leg) + optional LIVESTREAM.
-- Chạy tay trên DB rồi RESTART BE (ddl-auto:none).

CREATE TABLE IF NOT EXISTS public.operation_plan_items (
    id uuid PRIMARY KEY,
    operation_plan_id uuid NOT NULL REFERENCES public.operation_plans (id) ON DELETE CASCADE,
    item_kind varchar(20) NOT NULL,
    anchor_checkpoint_id uuid REFERENCES public.operation_checkpoints (id) ON DELETE SET NULL,
    activity_id uuid,
    required boolean NOT NULL DEFAULT false,
    title varchar(200) NOT NULL,
    planned_start timestamp with time zone,
    planned_end timestamp with time zone,
    sort_order integer NOT NULL DEFAULT 0,
    config jsonb NOT NULL DEFAULT '{}'::jsonb,
    created_at timestamp with time zone NOT NULL DEFAULT now(),
    updated_at timestamp with time zone NOT NULL DEFAULT now(),
    CONSTRAINT operation_plan_items_kind_chk CHECK (item_kind IN ('ATTENDANCE', 'LIVESTREAM'))
);

CREATE INDEX IF NOT EXISTS idx_operation_plan_items_plan
    ON public.operation_plan_items (operation_plan_id, sort_order);

CREATE INDEX IF NOT EXISTS idx_operation_plan_items_anchor
    ON public.operation_plan_items (anchor_checkpoint_id);

COMMENT ON TABLE public.operation_plan_items IS
    'Plan-level operational items under itinerary spine: required boarding ATTENDANCE per transfer leg; optional LIVESTREAM under activity';
COMMENT ON COLUMN public.operation_plan_items.config IS
    'DEPRECATED — replaced by attendance_config / livestream_config / vehicle_inspection_config (see V83).';

