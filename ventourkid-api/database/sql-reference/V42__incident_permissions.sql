-- V42__incident_permissions.sql
-- Epic 17: seed incident RBAC permissions required by
-- IncidentController and IncidentManagementController.
--
-- Uses gen_random_uuid() to avoid colliding with existing permission IDs
-- already present in shared environments.

INSERT INTO permissions (id, code, name, description, created_at, updated_at)
VALUES
    (gen_random_uuid(), 'INCIDENT_REPORT', 'Report incidents', 'Create incident reports, attach evidence, and raise missing-student alerts from the field.', NOW(), NOW()),
    (gen_random_uuid(), 'INCIDENT_VIEW', 'View incidents', 'View incident details and tour incident lists for assigned field or management work.', NOW(), NOW()),
    (gen_random_uuid(), 'INCIDENT_VIEW_CHILD', 'View child incidents', 'View incident reports related to a linked child (parent portal).', NOW(), NOW()),
    (gen_random_uuid(), 'INCIDENT_MANAGE', 'Manage incidents', 'Acknowledge, escalate, resolve incidents and view incident statistics.', NOW(), NOW())
ON CONFLICT (code) DO NOTHING;

WITH grants(role_code, permission_code) AS (
    VALUES
        -- Field actors (UC-INC-01/02, UC-EMG-01, UC-GUI-03)
        ('TOUR_GUIDE', 'INCIDENT_REPORT'),
        ('TOUR_GUIDE', 'INCIDENT_VIEW'),
        ('TEACHER', 'INCIDENT_REPORT'),
        ('TEACHER', 'INCIDENT_VIEW'),

        -- Parent child view (UC-PAR-09)
        ('PARENT', 'INCIDENT_VIEW_CHILD'),

        -- Tour Manager operations (UC-INC-03..06)
        ('TOUR_MANAGER', 'INCIDENT_VIEW'),
        ('TOUR_MANAGER', 'INCIDENT_VIEW_CHILD'),
        ('TOUR_MANAGER', 'INCIDENT_MANAGE'),

        -- Operator support / admin
        ('TOUR_OPERATOR_STAFF', 'INCIDENT_VIEW'),
        ('ADMIN', 'INCIDENT_REPORT'),
        ('ADMIN', 'INCIDENT_VIEW'),
        ('ADMIN', 'INCIDENT_VIEW_CHILD'),
        ('ADMIN', 'INCIDENT_MANAGE')
)
INSERT INTO role_permissions (role_id, permission_id, granted_at)
SELECT r.id, p.id, NOW()
FROM grants g
JOIN roles r ON r.code = g.role_code
JOIN permissions p ON p.code = g.permission_code
ON CONFLICT (role_id, permission_id) DO NOTHING;
