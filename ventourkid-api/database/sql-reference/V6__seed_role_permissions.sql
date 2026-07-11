INSERT INTO permissions (id, code, name, description, created_at, updated_at)
VALUES
    ('10000000-0000-4000-8000-000000000001', 'DASHBOARD_ADMIN_VIEW', 'View admin dashboard', 'Access the administrator dashboard', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000002', 'DASHBOARD_SCHOOL_VIEW', 'View school dashboard', 'Access the school dashboard', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000003', 'DASHBOARD_STAFF_VIEW', 'View staff dashboard', 'Access the operational staff dashboard', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000004', 'SCHOOL_MANAGE', 'Manage schools', 'Create and maintain school records', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000005', 'USER_MANAGE', 'Manage users', 'Create and maintain user accounts', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000006', 'ROLE_MANAGE', 'Manage roles', 'Configure roles and permissions', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000007', 'APPROVAL_VIEW', 'View approvals', 'Review administrative approval requests', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000008', 'AUDIT_LOG_VIEW', 'View audit logs', 'Review security and administration audit logs', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000009', 'TOUR_VIEW', 'View tours', 'View tour information', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000010', 'TRACKING_VIEW', 'View tracking', 'View live tour tracking', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000011', 'TOUR_REQUEST_VIEW', 'View tour requests', 'View and process tour requests', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000012', 'ROSTER_VIEW', 'View rosters', 'View tour participant rosters', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000013', 'DOCUMENT_REVIEW', 'Review documents', 'Review tour documents and consent records', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000014', 'TEACHER_VIEW', 'View teachers', 'View teacher records', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000015', 'MESSAGE_VIEW', 'View messages', 'Access platform messaging', NOW(), NOW())
ON CONFLICT (code) DO NOTHING;

WITH grants(role_code, permission_code) AS (
    VALUES
        ('ADMIN', 'DASHBOARD_ADMIN_VIEW'), ('ADMIN', 'SCHOOL_MANAGE'),
        ('ADMIN', 'USER_MANAGE'), ('ADMIN', 'ROLE_MANAGE'),
        ('ADMIN', 'APPROVAL_VIEW'), ('ADMIN', 'AUDIT_LOG_VIEW'),
        ('ADMIN', 'TOUR_VIEW'), ('ADMIN', 'TRACKING_VIEW'),
        ('ADMIN', 'TOUR_REQUEST_VIEW'), ('ADMIN', 'ROSTER_VIEW'),
        ('ADMIN', 'DOCUMENT_REVIEW'), ('ADMIN', 'TEACHER_VIEW'),
        ('ADMIN', 'MESSAGE_VIEW'),
        ('SCHOOL_REPRESENTATIVE', 'DASHBOARD_SCHOOL_VIEW'),
        ('SCHOOL_REPRESENTATIVE', 'TOUR_VIEW'),
        ('SCHOOL_REPRESENTATIVE', 'TRACKING_VIEW'),
        ('SCHOOL_REPRESENTATIVE', 'TOUR_REQUEST_VIEW'),
        ('SCHOOL_REPRESENTATIVE', 'ROSTER_VIEW'),
        ('SCHOOL_REPRESENTATIVE', 'DOCUMENT_REVIEW'),
        ('SCHOOL_REPRESENTATIVE', 'TEACHER_VIEW'),
        ('SCHOOL_REPRESENTATIVE', 'MESSAGE_VIEW'),
        ('SALES_STAFF', 'DASHBOARD_STAFF_VIEW'), ('SALES_STAFF', 'TOUR_VIEW'),
        ('SALES_STAFF', 'TOUR_REQUEST_VIEW'),
        ('TOUR_MANAGER', 'DASHBOARD_STAFF_VIEW'), ('TOUR_MANAGER', 'TOUR_VIEW'),
        ('TOUR_MANAGER', 'TRACKING_VIEW'), ('TOUR_MANAGER', 'APPROVAL_VIEW'),
        ('TOUR_OPERATOR_STAFF', 'DASHBOARD_STAFF_VIEW'),
        ('TOUR_OPERATOR_STAFF', 'TOUR_VIEW'),
        ('TOUR_OPERATOR_STAFF', 'TRACKING_VIEW'),
        ('TOUR_OPERATOR_STAFF', 'ROSTER_VIEW'),
        ('TEACHER', 'DASHBOARD_STAFF_VIEW'), ('TEACHER', 'TOUR_VIEW'),
        ('TEACHER', 'TRACKING_VIEW'), ('TEACHER', 'ROSTER_VIEW'),
        ('TEACHER', 'DOCUMENT_REVIEW')
)
INSERT INTO role_permissions (role_id, permission_id, granted_at)
SELECT r.id, p.id, NOW()
FROM grants g
JOIN roles r ON r.code = g.role_code
JOIN permissions p ON p.code = g.permission_code
ON CONFLICT (role_id, permission_id) DO NOTHING;
