-- WF5 Phase A — Tour Closing checklist (1 plan = 1 row, gates in JSONB).
-- Apply manually on Supabase / Postgres (project does not use Flyway auto-migrate).
-- Idempotent.

CREATE TABLE IF NOT EXISTS public.tour_closing_checklists (
    id                  uuid PRIMARY KEY,
    operation_plan_id   uuid NOT NULL UNIQUE
                        REFERENCES public.operation_plans (id) ON DELETE CASCADE,
    status              varchar(32) NOT NULL DEFAULT 'IN_PROGRESS',
    gates               jsonb NOT NULL DEFAULT '{}'::jsonb,
    report_snapshot     jsonb NULL,
    feedbacks           jsonb NOT NULL DEFAULT '[]'::jsonb,
    completed_at        timestamptz NULL,
    completed_by        uuid NULL,
    created_at          timestamptz NOT NULL DEFAULT now(),
    updated_at          timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT tour_closing_checklists_status_chk CHECK (
        status IN ('IN_PROGRESS', 'READY_TO_COMPLETE', 'COMPLETED', 'REJECTED')
    )
);

CREATE INDEX IF NOT EXISTS idx_tour_closing_checklists_status
    ON public.tour_closing_checklists (status);

COMMENT ON TABLE public.tour_closing_checklists IS
    'WF5 Phase A end-tour checklist; gates JSON is orchestration state, source of truth stays in attendance/trackers/incidents';

COMMENT ON COLUMN public.tour_closing_checklists.gates IS
    'JSON keys: finalAttendance, handover, devices, incidents, report. Hard ready-gates exclude report (BR-105 report after COMPLETED)';

COMMENT ON COLUMN public.tour_closing_checklists.report_snapshot IS
    'Phase C — generated after plan COMPLETED; unused in Phase A';

COMMENT ON COLUMN public.tour_closing_checklists.feedbacks IS
    'Phase C — SchoolRep/Parent feedback array; unused in Phase A';
