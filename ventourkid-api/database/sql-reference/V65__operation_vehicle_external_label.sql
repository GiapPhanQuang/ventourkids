-- School-assigned bus label from roster import (e.g. "Xe số 01").
-- Apply manually when ddl-auto: none.

ALTER TABLE public.operation_vehicles
    ADD COLUMN IF NOT EXISTS external_label varchar(80);

COMMENT ON COLUMN public.operation_vehicles.external_label IS
    'School bus label from roster import (Xe số N); distinct from plate_number / registry link';

CREATE UNIQUE INDEX IF NOT EXISTS uq_operation_vehicles_plan_external_label
    ON public.operation_vehicles (operation_plan_id, lower(external_label))
    WHERE external_label IS NOT NULL;
