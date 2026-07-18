INSERT INTO permissions (id, code, name, description, created_at, updated_at)
VALUES
    ('10000000-0000-4000-8000-00000000002A', 'MEDIA_MANAGE', 'Manage S3 media', 'List, upload, download, and delete S3 media objects', NOW(), NOW())
ON CONFLICT (code) DO NOTHING;

WITH grants(role_code, permission_code) AS (
    VALUES
        ('ADMIN', 'MEDIA_MANAGE')
)
INSERT INTO role_permissions (role_id, permission_id, granted_at)
SELECT r.id, p.id, NOW()
FROM grants g
JOIN roles r ON r.code = g.role_code
JOIN permissions p ON p.code = g.permission_code
ON CONFLICT (role_id, permission_id) DO NOTHING;
