ALTER TABLE accounts ALTER COLUMN phone_number DROP NOT NULL;

ALTER TABLE accounts
    ADD CONSTRAINT ck_accounts_auth_identifier
    CHECK (phone_number IS NOT NULL OR email IS NOT NULL);

INSERT INTO permissions (id, code, name, description, created_at, updated_at)
VALUES
    ('10000000-0000-4000-8000-000000000016', 'PROFILE_READ', 'Read own profile', 'Read the authenticated account profile', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000017', 'PROFILE_UPDATE', 'Update own profile', 'Update the authenticated account profile', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000018', 'DATA_ANONYMIZATION_REQUEST', 'Request anonymization', 'Request anonymization of the authenticated account', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000019', 'DATA_ANONYMIZATION_APPROVE', 'Approve anonymization', 'Approve account anonymization requests', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000020', 'ACCOUNT_MANAGE', 'Manage accounts', 'Lock and unlock user accounts', NOW(), NOW())
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id, granted_at)
SELECT r.id, p.id, NOW()
FROM roles r
CROSS JOIN permissions p
WHERE p.code IN ('PROFILE_READ', 'PROFILE_UPDATE', 'DATA_ANONYMIZATION_REQUEST')
ON CONFLICT (role_id, permission_id) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id, granted_at)
SELECT r.id, p.id, NOW()
FROM roles r
JOIN permissions p ON p.code IN ('DATA_ANONYMIZATION_APPROVE', 'ACCOUNT_MANAGE')
WHERE r.code = 'ADMIN'
ON CONFLICT (role_id, permission_id) DO NOTHING;
