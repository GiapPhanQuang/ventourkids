-- Split operation_plan_items.config into kind-specific JSONB columns.
-- Apply manually (ddl-auto:none), then restart API.

ALTER TABLE public.operation_plan_items
    ADD COLUMN IF NOT EXISTS attendance_config jsonb NOT NULL DEFAULT '{}'::jsonb,
    ADD COLUMN IF NOT EXISTS livestream_config jsonb NOT NULL DEFAULT '{}'::jsonb,
    ADD COLUMN IF NOT EXISTS vehicle_inspection_config jsonb NOT NULL DEFAULT '{}'::jsonb;

COMMENT ON COLUMN public.operation_plan_items.attendance_config IS
    'ATTENDANCE-only JSON: perVehicle, legType, attendanceMode, faceRecognitionRequired';
COMMENT ON COLUMN public.operation_plan_items.livestream_config IS
    'LIVESTREAM-only JSON: audienceScope, audienceVehicleIds';
COMMENT ON COLUMN public.operation_plan_items.vehicle_inspection_config IS
    'VEHICLE_INSPECTION-only JSON: perVehicle, actorRole, guideVisibility, checklist, confirmations';

-- Backfill from legacy config by item_kind.
UPDATE public.operation_plan_items
SET attendance_config = COALESCE(config, '{}'::jsonb)
WHERE item_kind = 'ATTENDANCE'
  AND (attendance_config IS NULL OR attendance_config = '{}'::jsonb)
  AND config IS NOT NULL
  AND config <> '{}'::jsonb;

UPDATE public.operation_plan_items
SET livestream_config = COALESCE(config, '{}'::jsonb)
WHERE item_kind = 'LIVESTREAM'
  AND (livestream_config IS NULL OR livestream_config = '{}'::jsonb)
  AND config IS NOT NULL
  AND config <> '{}'::jsonb;

UPDATE public.operation_plan_items
SET vehicle_inspection_config = COALESCE(config, '{}'::jsonb)
WHERE item_kind = 'VEHICLE_INSPECTION'
  AND (vehicle_inspection_config IS NULL OR vehicle_inspection_config = '{}'::jsonb)
  AND config IS NOT NULL
  AND config <> '{}'::jsonb;

-- Drop legacy bag column after backfill.
ALTER TABLE public.operation_plan_items
    DROP COLUMN IF EXISTS config;
