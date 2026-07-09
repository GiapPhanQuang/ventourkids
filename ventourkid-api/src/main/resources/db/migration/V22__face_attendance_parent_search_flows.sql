CREATE SCHEMA IF NOT EXISTS face_vector;
CREATE SCHEMA IF NOT EXISTS parent;

ALTER TABLE schools
    ADD COLUMN IF NOT EXISTS school_code VARCHAR(64);

CREATE UNIQUE INDEX IF NOT EXISTS uq_schools_school_code
    ON schools (school_code)
    WHERE school_code IS NOT NULL;

CREATE TABLE IF NOT EXISTS attendance_sessions (
    id UUID PRIMARY KEY,
    tour_id UUID NOT NULL,
    school_id UUID,
    checkpoint_id UUID,
    session_type VARCHAR(30) NOT NULL DEFAULT 'FACE',
    status VARCHAR(30) NOT NULL DEFAULT 'OPEN',
    started_by UUID NOT NULL REFERENCES accounts(id),
    closed_by UUID REFERENCES accounts(id),
    started_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    closed_at TIMESTAMP WITH TIME ZONE,
    summary JSONB,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    CONSTRAINT ck_attendance_sessions_type CHECK (session_type IN ('FACE', 'MANUAL', 'MIXED')),
    CONSTRAINT ck_attendance_sessions_status CHECK (status IN ('OPEN', 'CLOSED', 'CANCELLED'))
);

CREATE INDEX IF NOT EXISTS idx_attendance_sessions_tour
    ON attendance_sessions (tour_id, status, started_at DESC);

CREATE TABLE IF NOT EXISTS attendance_records (
    id UUID PRIMARY KEY,
    session_id UUID NOT NULL REFERENCES attendance_sessions(id) ON DELETE CASCADE,
    student_id UUID NOT NULL REFERENCES students(id),
    final_status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    method VARCHAR(40) NOT NULL DEFAULT 'MANUAL_REQUIRED',
    confidence NUMERIC(8, 6),
    source_match_log_id UUID,
    override_reason TEXT,
    overridden_by UUID REFERENCES accounts(id),
    overridden_at TIMESTAMP WITH TIME ZONE,
    recorded_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    CONSTRAINT uq_attendance_records_session_student UNIQUE (session_id, student_id),
    CONSTRAINT ck_attendance_records_status CHECK (final_status IN ('PENDING', 'PRESENT', 'ABSENT', 'LATE')),
    CONSTRAINT ck_attendance_records_method CHECK (method IN ('FACE_RECOGNITION', 'LOW_CONFIDENCE', 'NOT_MATCHED', 'MANUAL_REQUIRED', 'MANUAL_OVERRIDE', 'OFFLINE_SYNC'))
);

CREATE INDEX IF NOT EXISTS idx_attendance_records_session_status
    ON attendance_records (session_id, final_status);

CREATE TABLE IF NOT EXISTS attendance_audit_events (
    id UUID PRIMARY KEY,
    session_id UUID NOT NULL REFERENCES attendance_sessions(id) ON DELETE CASCADE,
    student_id UUID REFERENCES students(id),
    actor_id UUID REFERENCES accounts(id),
    action VARCHAR(80) NOT NULL,
    reason TEXT,
    payload JSONB,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_attendance_audit_session_created
    ON attendance_audit_events (session_id, created_at DESC);

CREATE TABLE IF NOT EXISTS parent.parent_child_links (
    id UUID PRIMARY KEY,
    parent_user_id UUID NOT NULL REFERENCES accounts(id),
    student_id UUID NOT NULL REFERENCES students(id),
    school_id UUID NOT NULL REFERENCES schools(id),
    link_status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    linked_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    revoked_at TIMESTAMP WITH TIME ZONE,
    revoked_reason TEXT,
    verified_by_system BOOLEAN NOT NULL DEFAULT true,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    CONSTRAINT uq_parent_student UNIQUE (parent_user_id, student_id),
    CONSTRAINT ck_parent_child_link_status CHECK (link_status IN ('ACTIVE', 'REVOKED', 'SUSPENDED', 'PENDING'))
);

CREATE INDEX IF NOT EXISTS idx_parent_child_parent
    ON parent.parent_child_links (parent_user_id, link_status);

CREATE INDEX IF NOT EXISTS idx_parent_child_student
    ON parent.parent_child_links (student_id, link_status);

CREATE TABLE IF NOT EXISTS parent.child_consents (
    id UUID PRIMARY KEY,
    student_id UUID NOT NULL REFERENCES students(id),
    school_id UUID NOT NULL REFERENCES schools(id),
    consent_type VARCHAR(40) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    confirmed_by UUID REFERENCES accounts(id),
    revoked_by UUID REFERENCES accounts(id),
    revoked_reason TEXT,
    confirmed_at TIMESTAMP WITH TIME ZONE,
    revoked_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    CONSTRAINT uq_child_consent_type UNIQUE (student_id, consent_type),
    CONSTRAINT ck_child_consent_type CHECK (consent_type IN ('FACE_ATTENDANCE', 'MEDIA_AND_LIVESTREAM', 'INDIVIDUAL_TRACKER')),
    CONSTRAINT ck_child_consent_status CHECK (status IN ('GRANTED', 'PENDING', 'REVOKED', 'NOT_APPLICABLE'))
);

CREATE INDEX IF NOT EXISTS idx_child_consents_student
    ON parent.child_consents (student_id, consent_type, status);

CREATE TABLE IF NOT EXISTS parent.face_sample_submissions (
    id UUID PRIMARY KEY,
    parent_user_id UUID NOT NULL REFERENCES accounts(id),
    student_id UUID NOT NULL REFERENCES students(id),
    image_url TEXT NOT NULL,
    captured_at TIMESTAMP WITH TIME ZONE,
    status VARCHAR(30) NOT NULL DEFAULT 'ENROLLING',
    face_profile_id UUID,
    face_sample_id UUID,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    CONSTRAINT ck_parent_face_submission_status CHECK (status IN ('ENROLLING', 'APPROVED', 'REJECTED'))
);

CREATE TABLE IF NOT EXISTS parent.audit_events (
    id UUID PRIMARY KEY,
    parent_user_id UUID REFERENCES accounts(id),
    student_id UUID REFERENCES students(id),
    action VARCHAR(80) NOT NULL,
    reason TEXT,
    payload JSONB,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_parent_audit_student_created
    ON parent.audit_events (student_id, created_at DESC);

CREATE TABLE IF NOT EXISTS face_vector.elasticsearch_sync_outbox (
    id UUID PRIMARY KEY,
    event_type VARCHAR(100) NOT NULL,
    aggregate_type VARCHAR(100) NOT NULL,
    aggregate_id UUID NOT NULL,
    payload JSONB NOT NULL,
    sync_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    retry_count INTEGER NOT NULL DEFAULT 0,
    last_error TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    synced_at TIMESTAMP WITH TIME ZONE,
    processed_at TIMESTAMP WITH TIME ZONE,
    CONSTRAINT ck_es_sync_status CHECK (sync_status IN ('PENDING', 'SYNCED', 'FAILED'))
);

CREATE INDEX IF NOT EXISTS idx_es_sync_outbox_status
    ON face_vector.elasticsearch_sync_outbox (sync_status, created_at);

CREATE INDEX IF NOT EXISTS idx_es_sync_outbox_aggregate
    ON face_vector.elasticsearch_sync_outbox (aggregate_type, aggregate_id);

INSERT INTO permissions (id, code, name, description, created_at, updated_at)
VALUES
    ('10000000-0000-4000-8000-000000000021', 'ATTENDANCE_MANAGE', 'Manage attendance sessions', 'Start, review, override, and close attendance sessions', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000022', 'PARENT_CHILD_MANAGE', 'Manage linked children', 'Link children and manage parent-child access', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000023', 'SEARCH_VIEW', 'Use protected search', 'Search students and approved media through backend APIs', NOW(), NOW())
ON CONFLICT (code) DO NOTHING;

WITH grants(role_code, permission_code) AS (
    VALUES
        ('PARENT', 'PARENT_CHILD_MANAGE'),
        ('PARENT', 'SEARCH_VIEW'),
        ('TEACHER', 'ATTENDANCE_MANAGE'),
        ('TEACHER', 'SEARCH_VIEW'),
        ('TOUR_GUIDE', 'ATTENDANCE_MANAGE'),
        ('TOUR_GUIDE', 'SEARCH_VIEW'),
        ('TOUR_MANAGER', 'ATTENDANCE_MANAGE'),
        ('TOUR_MANAGER', 'SEARCH_VIEW'),
        ('OBSERVER', 'SEARCH_VIEW'),
        ('ADMIN', 'ATTENDANCE_MANAGE'),
        ('ADMIN', 'PARENT_CHILD_MANAGE'),
        ('ADMIN', 'SEARCH_VIEW')
)
INSERT INTO role_permissions (role_id, permission_id, granted_at)
SELECT r.id, p.id, NOW()
FROM grants g
JOIN roles r ON r.code = g.role_code
JOIN permissions p ON p.code = g.permission_code
ON CONFLICT (role_id, permission_id) DO NOTHING;
