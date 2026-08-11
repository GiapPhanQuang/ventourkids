-- Manual deployment required: ddl-auto is disabled and Flyway does not run at runtime.
ALTER TABLE public.incident_reports
    ADD COLUMN IF NOT EXISTS operational_context_snapshot jsonb NULL;

COMMENT ON COLUMN public.incident_reports.operational_context_snapshot IS
    'Immutable v1 operational search snapshot for LOST_STUDENT incidents. Vehicle GPS is explicitly distinct from student GPS.';

-- Imported teachers and accompanying parents may report field incidents only for their active plan.
UPDATE public.trip_field_grants
SET capabilities = CASE
    WHEN capabilities @> '["INCIDENT_REPORT"]'::jsonb THEN capabilities
    ELSE capabilities || '["INCIDENT_REPORT"]'::jsonb
END
WHERE status = 'ACTIVE';
