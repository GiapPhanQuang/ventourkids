-- Free-form CONTENT checkpoints under an existing destination (no catalog activity).
ALTER TABLE public.operation_checkpoints
    ADD COLUMN IF NOT EXISTS destination_id uuid;

COMMENT ON COLUMN public.operation_checkpoints.destination_id IS
    'Destination this stop belongs to. Set from catalog activity on seed, or explicitly for free-form operator-added stops.';

-- Backfill from activity_templates when possible.
UPDATE public.operation_checkpoints oc
SET destination_id = at.destination_id
FROM public.activity_templates at
WHERE oc.activity_id = at.id
  AND oc.destination_id IS NULL
  AND at.destination_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_operation_checkpoints_destination
    ON public.operation_checkpoints (operation_plan_id, destination_id);
