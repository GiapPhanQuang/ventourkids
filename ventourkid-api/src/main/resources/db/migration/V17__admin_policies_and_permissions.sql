CREATE TABLE IF NOT EXISTS system_policies (
    id UUID PRIMARY KEY,
    code VARCHAR(80) NOT NULL UNIQUE,
    name VARCHAR(150) NOT NULL,
    category VARCHAR(80) NOT NULL,
    value_text VARCHAR(500) NOT NULL,
    description VARCHAR(500),
    updated_by UUID,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE IF NOT EXISTS data_retention_policies (
    id UUID PRIMARY KEY,
    code VARCHAR(80) NOT NULL UNIQUE,
    name VARCHAR(150) NOT NULL,
    retention_days INTEGER NOT NULL,
    expiration_action VARCHAR(40) NOT NULL,
    description VARCHAR(500),
    updated_by UUID,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT ck_data_retention_policies_days CHECK (retention_days >= 1),
    CONSTRAINT ck_data_retention_policies_action CHECK (
        expiration_action IN ('ARCHIVE', 'ANONYMIZE', 'HARD_DELETE')
    )
);

INSERT INTO permissions (id, code, name, description, created_at, updated_at)
VALUES
    ('10000000-0000-4000-8000-000000000016', 'LIVESTREAM_VIEW', 'View livestream operations', 'View livestream sessions and live operations', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000017', 'LIVESTREAM_MANAGE', 'Manage livestream operations', 'Manage livestream sessions and recordings', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000018', 'SESSION_MANAGE', 'Manage sessions', 'View and invalidate active sessions', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000019', 'SYSTEM_POLICY_MANAGE', 'Manage system policies', 'Configure global system policies', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000020', 'DATA_RETENTION_MANAGE', 'Manage data retention', 'Configure data retention windows and expiry actions', NOW(), NOW())
ON CONFLICT (code) DO NOTHING;

WITH grants(role_code, permission_code) AS (
    VALUES
        ('ADMIN', 'LIVESTREAM_VIEW'),
        ('ADMIN', 'LIVESTREAM_MANAGE'),
        ('ADMIN', 'SESSION_MANAGE'),
        ('ADMIN', 'SYSTEM_POLICY_MANAGE'),
        ('ADMIN', 'DATA_RETENTION_MANAGE')
)
INSERT INTO role_permissions (role_id, permission_id, granted_at)
SELECT r.id, p.id, NOW()
FROM grants g
JOIN roles r ON r.code = g.role_code
JOIN permissions p ON p.code = g.permission_code
ON CONFLICT (role_id, permission_id) DO NOTHING;

INSERT INTO system_policies (id, code, name, category, value_text, description, created_at, updated_at)
VALUES
    ('20000000-0000-4000-8000-000000000001', 'SESSION_TIMEOUT_MINUTES', 'Session timeout', 'SECURITY', '30', 'Inactive browser sessions are considered stale after this many minutes.', NOW(), NOW()),
    ('20000000-0000-4000-8000-000000000002', 'TRACKING_STALE_MINUTES', 'Tracking stale threshold', 'TRACKING', '10', 'Tracker data older than this threshold is marked stale.', NOW(), NOW()),
    ('20000000-0000-4000-8000-000000000003', 'AI_APPROVED_SOURCES_ONLY', 'AI approved sources only', 'AI', 'true', 'AI answers must stay within approved VentourKids sources.', NOW(), NOW()),
    ('20000000-0000-4000-8000-000000000004', 'MEDIA_REVIEW_REQUIRED', 'Media review required', 'MEDIA', 'true', 'Uploaded tour media requires moderation before visibility.', NOW(), NOW()),
    ('20000000-0000-4000-8000-000000000005', 'NOTIFICATION_RETRY_LIMIT', 'Notification retry limit', 'NOTIFICATION', '3', 'Maximum retry attempts for high-priority notification delivery.', NOW(), NOW())
ON CONFLICT (code) DO NOTHING;

INSERT INTO data_retention_policies (id, code, name, retention_days, expiration_action, description, created_at, updated_at)
VALUES
    ('30000000-0000-4000-8000-000000000001', 'TOUR_HISTORY', 'Tour history', 1825, 'ARCHIVE', 'Completed tour summaries and operational records.', NOW(), NOW()),
    ('30000000-0000-4000-8000-000000000002', 'LOCATION_TELEMETRY', 'Location telemetry', 90, 'HARD_DELETE', 'Raw GPS and tracker telemetry.', NOW(), NOW()),
    ('30000000-0000-4000-8000-000000000003', 'LIVESTREAM_RECORDINGS', 'Livestream recordings', 30, 'HARD_DELETE', 'Stored livestream recordings after tours.', NOW(), NOW()),
    ('30000000-0000-4000-8000-000000000004', 'MEDIA', 'Tour media', 365, 'ARCHIVE', 'Approved tour photos and videos.', NOW(), NOW()),
    ('30000000-0000-4000-8000-000000000005', 'INCIDENT_RECORDS', 'Incident records', 1825, 'ARCHIVE', 'Incident reports and evidence metadata.', NOW(), NOW()),
    ('30000000-0000-4000-8000-000000000006', 'AUDIT_LOGS', 'Audit logs', 365, 'ARCHIVE', 'Security and administrative audit events.', NOW(), NOW()),
    ('30000000-0000-4000-8000-000000000007', 'FACE_ENROLLMENT', 'Face enrollment data', 180, 'ANONYMIZE', 'Face attendance enrollment references.', NOW(), NOW())
ON CONFLICT (code) DO NOTHING;
