CREATE TABLE IF NOT EXISTS account_audit_events (
    id UUID PRIMARY KEY,
    actor_account_id UUID NOT NULL,
    target_account_id UUID NOT NULL,
    action VARCHAR(80) NOT NULL,
    reason VARCHAR(500),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_account_audit_events_target
    ON account_audit_events(target_account_id, created_at);

CREATE TABLE IF NOT EXISTS data_anonymization_requests (
    id UUID PRIMARY KEY,
    requester_account_id UUID NOT NULL REFERENCES accounts(id),
    target_account_id UUID NOT NULL REFERENCES accounts(id),
    status VARCHAR(40) NOT NULL,
    reason VARCHAR(500),
    resolved_by UUID,
    resolved_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT ck_data_anonymization_requests_status CHECK (
        status IN ('REQUESTED', 'APPROVED', 'COMPLETED', 'REJECTED')
    )
);

CREATE INDEX IF NOT EXISTS idx_data_anonymization_requests_target
    ON data_anonymization_requests(target_account_id, status);
