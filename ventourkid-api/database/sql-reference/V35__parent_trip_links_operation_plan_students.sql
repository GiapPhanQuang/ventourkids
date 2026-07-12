-- Parent dashboard phase: authorize parents per operation plan trip, not by long-lived child links.

CREATE TABLE IF NOT EXISTS operation_plan_students (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    operation_plan_id UUID NOT NULL REFERENCES operation_plans(id) ON DELETE CASCADE,
    roster_student_id UUID NOT NULL REFERENCES booking_roster_students(id) ON DELETE CASCADE,
    participation_status VARCHAR(32) NOT NULL DEFAULT 'REGISTERED'
        CONSTRAINT ck_operation_plan_students_participation_status
        CHECK (participation_status IN ('REGISTERED', 'WITHDRAWN')),
    group_id UUID,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    CONSTRAINT uq_operation_plan_students_plan_roster UNIQUE (operation_plan_id, roster_student_id)
);

CREATE INDEX IF NOT EXISTS idx_operation_plan_students_roster
    ON operation_plan_students(roster_student_id);

CREATE TABLE IF NOT EXISTS parent_trip_links (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    parent_profile_id UUID NOT NULL REFERENCES parent_profiles(id) ON DELETE CASCADE,
    operation_plan_id UUID NOT NULL REFERENCES operation_plans(id) ON DELETE CASCADE,
    roster_student_id UUID NOT NULL REFERENCES booking_roster_students(id) ON DELETE CASCADE,
    status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE'
        CONSTRAINT ck_parent_trip_links_status
        CHECK (status IN ('ACTIVE', 'EXPIRED', 'REVOKED')),
    guardian_name VARCHAR(160),
    relationship VARCHAR(80),
    contact_phone VARCHAR(32),
    note VARCHAR(500),
    linked_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    expires_at TIMESTAMP WITH TIME ZONE,
    revoked_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_parent_trip_links_active
    ON parent_trip_links(parent_profile_id, operation_plan_id, roster_student_id)
    WHERE status = 'ACTIVE';

CREATE INDEX IF NOT EXISTS idx_parent_trip_links_parent_status
    ON parent_trip_links(parent_profile_id, status);

CREATE INDEX IF NOT EXISTS idx_parent_trip_links_roster_plan
    ON parent_trip_links(roster_student_id, operation_plan_id);

CREATE INDEX IF NOT EXISTS idx_booking_roster_students_parent_phone_hash
    ON booking_roster_students(parent_phone_hash)
    WHERE parent_phone_hash IS NOT NULL AND roster_status = 'ACTIVE';
