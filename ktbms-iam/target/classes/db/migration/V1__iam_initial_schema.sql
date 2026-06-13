-- ============================================================
-- KTBMS IAM - V1 Initial Schema
-- UC-AUTH-01..07 | ADR-001..004
-- ============================================================

CREATE TABLE IF NOT EXISTS users (
    id               UUID         NOT NULL DEFAULT gen_random_uuid(),
    email_hash       VARCHAR(255),
    email_encrypted  TEXT,
    phone_hash       VARCHAR(255),
    phone_encrypted  TEXT,
    password_hash    TEXT,
    display_name     VARCHAR(255),
    status           VARCHAR(50)  NOT NULL DEFAULT 'PENDING_VERIFICATION',
    auth_provider    VARCHAR(50)  NOT NULL DEFAULT 'LOCAL',
    anonymized_at    TIMESTAMPTZ,
    anonymized_ref   VARCHAR(255),
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    created_by       VARCHAR(255),
    CONSTRAINT pk_users PRIMARY KEY (id),
    CONSTRAINT uq_users_email_hash UNIQUE (email_hash),
    CONSTRAINT uq_users_phone_hash UNIQUE (phone_hash)
);

CREATE INDEX IF NOT EXISTS idx_users_status ON users (status);

-- Roles reference table
CREATE TABLE IF NOT EXISTS roles (
    id    UUID         NOT NULL DEFAULT gen_random_uuid(),
    code  VARCHAR(100) NOT NULL,
    name  VARCHAR(255) NOT NULL,
    CONSTRAINT pk_roles PRIMARY KEY (id),
    CONSTRAINT uq_roles_code UNIQUE (code)
);

-- Seed default roles
INSERT INTO roles (code, name) VALUES
    ('PARENT',              'Parent'),
    ('SCHOOL_REPRESENTATIVE','School Representative'),
    ('TEACHER',             'Teacher'),
    ('SALES',               'Sales Staff'),
    ('TOUR_MANAGER',        'Tour Manager'),
    ('TOUR_OPERATOR',       'Tour Operator Staff'),
    ('TOUR_GUIDE',          'Tour Guide'),
    ('ADMIN',               'Admin')
ON CONFLICT (code) DO NOTHING;

-- User-Role join table
CREATE TABLE IF NOT EXISTS user_roles (
    user_id      UUID         NOT NULL,
    role_id      UUID         NOT NULL,
    assigned_by  UUID,
    assigned_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT pk_user_roles PRIMARY KEY (user_id, role_id),
    CONSTRAINT fk_ur_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_ur_role FOREIGN KEY (role_id) REFERENCES roles (id)
);

-- Sessions (refresh token persistence - ADR-001)
CREATE TABLE IF NOT EXISTS user_sessions (
    id                  UUID         NOT NULL DEFAULT gen_random_uuid(),
    user_id             UUID         NOT NULL,
    refresh_token_hash  TEXT         NOT NULL,
    device_info         TEXT,
    ip_hash             VARCHAR(255),
    expires_at          TIMESTAMPTZ  NOT NULL,
    revoked_at          TIMESTAMPTZ,
    revoked_reason      TEXT,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT pk_user_sessions PRIMARY KEY (id),
    CONSTRAINT fk_us_user FOREIGN KEY (user_id) REFERENCES users (id)
);

CREATE INDEX IF NOT EXISTS idx_user_sessions_user_revoked
    ON user_sessions (user_id, revoked_at);

-- Data anonymization requests (UC-AUTH-07, ADR-004)
CREATE TABLE IF NOT EXISTS data_anonymization_requests (
    id                      UUID         NOT NULL DEFAULT gen_random_uuid(),
    requester_user_id       UUID         NOT NULL,
    target_user_id          UUID         NOT NULL,
    scope                   VARCHAR(100) NOT NULL,
    reason                  TEXT,
    status                  VARCHAR(50)  NOT NULL DEFAULT 'REQUESTED',
    legal_hold_checked_at   TIMESTAMPTZ,
    resolved_by             UUID,
    resolved_at             TIMESTAMPTZ,
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT pk_data_anon_requests PRIMARY KEY (id)
);

CREATE INDEX IF NOT EXISTS idx_anon_req_target_status
    ON data_anonymization_requests (target_user_id, status);

-- Audit log (ADR-003)
CREATE TABLE IF NOT EXISTS audit_logs (
    id             UUID         NOT NULL DEFAULT gen_random_uuid(),
    event_type     VARCHAR(100) NOT NULL,
    actor_user_id  UUID,
    target_user_id UUID,
    reason         TEXT,
    correlation_id VARCHAR(255),
    metadata       JSONB,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT pk_audit_logs PRIMARY KEY (id)
);

CREATE INDEX IF NOT EXISTS idx_audit_logs_target ON audit_logs (target_user_id, event_type);
CREATE INDEX IF NOT EXISTS idx_audit_logs_created ON audit_logs (created_at);
