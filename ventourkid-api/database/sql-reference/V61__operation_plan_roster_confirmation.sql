-- Wave B / BR-55: school roster confirmation (ONLINE School Rep or OFFLINE phone proxy).
-- Apply manually when ddl-auto: none.

ALTER TABLE operation_plans
    ADD COLUMN IF NOT EXISTS school_roster_confirmed_at TIMESTAMPTZ NULL,
    ADD COLUMN IF NOT EXISTS school_roster_confirmed_by UUID NULL,
    ADD COLUMN IF NOT EXISTS school_roster_confirmation_channel VARCHAR(32) NULL,
    ADD COLUMN IF NOT EXISTS school_roster_confirmation_note TEXT NULL;

COMMENT ON COLUMN operation_plans.school_roster_confirmed_at IS
    'BR-55: when final student count was confirmed (School Rep online or Ops phone proxy)';
COMMENT ON COLUMN operation_plans.school_roster_confirmation_channel IS
    'SCHOOL_ONLINE | PHONE_PROXY';
