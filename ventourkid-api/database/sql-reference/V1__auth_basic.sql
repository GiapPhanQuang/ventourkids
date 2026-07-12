CREATE TABLE accounts (
    id UUID PRIMARY KEY,
    phone_number VARCHAR(20) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(255),
    role VARCHAR(64) NOT NULL DEFAULT 'PARENT',
    status VARCHAR(64) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT ck_accounts_role CHECK (
        role IN (
            'PARENT',
            'SCHOOL_REPRESENTATIVE',
            'TEACHER',
            'TOUR_GUIDE',
            'SALES_STAFF',
            'TOUR_MANAGER',
            'TOUR_OPERATOR_STAFF',
            'ADMIN'
        )
    ),
    CONSTRAINT ck_accounts_status CHECK (
        status IN (
            'ACTIVE',
            'PENDING_SCHOOL_REVIEW',
            'LOCKED',
            'SUSPENDED',
            'DEACTIVATED',
            'ANONYMIZED'
        )
    )
);

CREATE TABLE refresh_sessions (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES accounts(id),
    refresh_token_hash VARCHAR(255) NOT NULL UNIQUE,
    device_id VARCHAR(255),
    ip_address VARCHAR(64),
    user_agent VARCHAR(512),
    revoked_at TIMESTAMP WITH TIME ZONE,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    rotated_from_session_id UUID
);

CREATE INDEX idx_refresh_sessions_account_id ON refresh_sessions(account_id);
CREATE INDEX idx_refresh_sessions_expires_at ON refresh_sessions(expires_at);
