CREATE TABLE IF NOT EXISTS bookings (
    id UUID PRIMARY KEY,
    school_id UUID NOT NULL,
    academic_year VARCHAR(20) NOT NULL DEFAULT '2026-2027',
    code VARCHAR(64),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS school_classes (
    id UUID PRIMARY KEY,
    school_id UUID NOT NULL,
    academic_year VARCHAR(20) NOT NULL,
    class_name VARCHAR(80) NOT NULL,
    normalized_class_name VARCHAR(80) NOT NULL,
    student_count INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_school_classes_scope UNIQUE (school_id, academic_year, normalized_class_name)
);

CREATE TABLE IF NOT EXISTS students (
    id UUID PRIMARY KEY,
    school_id UUID NOT NULL,
    student_code VARCHAR(64),
    full_name VARCHAR(160) NOT NULL,
    date_of_birth DATE,
    gender VARCHAR(20),
    parent_name VARCHAR(160),
    parent_phone_encrypted TEXT,
    parent_phone_masked VARCHAR(32),
    identity_hash VARCHAR(128) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_students_school_code UNIQUE (school_id, student_code),
    CONSTRAINT uk_students_identity_hash UNIQUE (school_id, identity_hash)
);

CREATE TABLE IF NOT EXISTS student_class_memberships (
    id UUID PRIMARY KEY,
    school_id UUID NOT NULL,
    student_id UUID NOT NULL REFERENCES students(id),
    class_id UUID NOT NULL REFERENCES school_classes(id),
    academic_year VARCHAR(20) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_student_class_membership UNIQUE (student_id, academic_year),
    CONSTRAINT uk_student_class_membership_scope UNIQUE (student_id, class_id, academic_year)
);

CREATE TABLE IF NOT EXISTS roster_import_batches (
    id UUID PRIMARY KEY,
    booking_id UUID NOT NULL REFERENCES bookings(id),
    school_id UUID NOT NULL,
    uploaded_by_account_id UUID,
    file_name VARCHAR(255) NOT NULL,
    file_hash VARCHAR(128) NOT NULL,
    status VARCHAR(32) NOT NULL,
    total_rows INTEGER NOT NULL DEFAULT 0,
    success_rows INTEGER NOT NULL DEFAULT 0,
    failed_rows INTEGER NOT NULL DEFAULT 0,
    created_classes INTEGER NOT NULL DEFAULT 0,
    failure_code VARCHAR(80),
    started_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    completed_at TIMESTAMP WITH TIME ZONE,
    CONSTRAINT uk_roster_import_file UNIQUE (booking_id, school_id, file_hash)
);

CREATE TABLE IF NOT EXISTS booking_roster_students (
    id UUID PRIMARY KEY,
    booking_id UUID NOT NULL REFERENCES bookings(id),
    student_id UUID NOT NULL REFERENCES students(id),
    class_id UUID NOT NULL REFERENCES school_classes(id),
    import_batch_id UUID NOT NULL REFERENCES roster_import_batches(id),
    row_number INTEGER NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_booking_roster_student UNIQUE (booking_id, student_id)
);

CREATE TABLE IF NOT EXISTS roster_audit_events (
    id UUID PRIMARY KEY,
    batch_id UUID NOT NULL REFERENCES roster_import_batches(id),
    booking_id UUID NOT NULL,
    school_id UUID NOT NULL,
    actor_account_id UUID,
    status VARCHAR(32) NOT NULL,
    total_rows INTEGER NOT NULL,
    success_rows INTEGER NOT NULL,
    failed_rows INTEGER NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_school_classes_school_year ON school_classes(school_id, academic_year);
CREATE INDEX IF NOT EXISTS idx_students_school_identity ON students(school_id, identity_hash);
CREATE INDEX IF NOT EXISTS idx_student_memberships_class ON student_class_memberships(class_id);
CREATE INDEX IF NOT EXISTS idx_booking_roster_booking ON booking_roster_students(booking_id);
CREATE INDEX IF NOT EXISTS idx_booking_roster_booking_class ON booking_roster_students(booking_id, class_id);
CREATE INDEX IF NOT EXISTS idx_roster_batches_booking ON roster_import_batches(booking_id, school_id);
