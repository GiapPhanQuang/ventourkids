INSERT INTO permissions (id, code, name, description, created_at, updated_at)
VALUES
    ('10000000-0000-4000-8000-000000000101', 'DESTINATION_VIEW', 'View destinations', 'Allows viewing destination partner catalog entries.', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000102', 'DESTINATION_MANAGE', 'Manage destinations', 'Allows creating, updating, activating and deactivating destination partners.', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000103', 'ACTIVITY_VIEW', 'View activities', 'Allows viewing activity catalog entries.', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000104', 'ACTIVITY_MANAGE', 'Manage activities', 'Allows creating, updating, activating and deactivating activities.', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000105', 'TOURPACKAGE_VIEW', 'View tour packages', 'Allows viewing tour package catalog entries.', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000106', 'TOURPACKAGE_MANAGE', 'Manage tour packages', 'Allows creating, updating and changing status of tour packages.', NOW(), NOW())
ON CONFLICT (code) DO NOTHING;

WITH grants(role_code, permission_code) AS (
    VALUES
        ('TOUR_MANAGER', 'DESTINATION_VIEW'),
        ('TOUR_MANAGER', 'DESTINATION_MANAGE'),
        ('TOUR_MANAGER', 'ACTIVITY_VIEW'),
        ('TOUR_MANAGER', 'ACTIVITY_MANAGE'),
        ('TOUR_MANAGER', 'TOURPACKAGE_VIEW'),
        ('TOUR_MANAGER', 'TOURPACKAGE_MANAGE'),
        ('TOUR_OPERATOR_STAFF', 'DESTINATION_VIEW'),
        ('TOUR_OPERATOR_STAFF', 'ACTIVITY_VIEW'),
        ('TOUR_OPERATOR_STAFF', 'TOURPACKAGE_VIEW'),
        ('TOUR_OPERATOR_STAFF', 'TOURPACKAGE_MANAGE'),
        ('ADMIN', 'DESTINATION_VIEW'),
        ('ADMIN', 'DESTINATION_MANAGE'),
        ('ADMIN', 'ACTIVITY_VIEW'),
        ('ADMIN', 'ACTIVITY_MANAGE'),
        ('ADMIN', 'TOURPACKAGE_VIEW'),
        ('ADMIN', 'TOURPACKAGE_MANAGE')
)
INSERT INTO role_permissions (role_id, permission_id, granted_at)
SELECT r.id, p.id, NOW()
FROM grants g
JOIN roles r ON r.code = g.role_code
JOIN permissions p ON p.code = g.permission_code
ON CONFLICT (role_id, permission_id) DO NOTHING;
