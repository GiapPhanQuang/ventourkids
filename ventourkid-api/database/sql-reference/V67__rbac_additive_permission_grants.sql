-- V67__rbac_additive_permission_grants.sql
-- Additive jsonb grants for existing roles (does NOT remove admin customizations).
-- Safe to re-run: only inserts missing permission codes into roles.permissions.

WITH grants(role_code, perm) AS (
    VALUES
        ('SALES_STAFF', 'BOOKING_MANAGE'),
        ('SALES_STAFF', 'CONTRACT_MANAGE'),
        ('SALES_STAFF', 'ROSTER_VIEW'),

        ('TOUR_MANAGER', 'CONTRACT_APPROVE'),
        ('TOUR_MANAGER', 'INCIDENT_VIEW'),
        ('TOUR_MANAGER', 'INCIDENT_MANAGE'),
        ('TOUR_MANAGER', 'ATTENDANCE_OPERATE'),
        ('TOUR_MANAGER', 'ROSTER_VIEW'),

        ('ADMIN', 'CONTRACT_APPROVE'),
        ('ADMIN', 'INCIDENT_VIEW'),
        ('ADMIN', 'INCIDENT_MANAGE'),
        ('ADMIN', 'ATTENDANCE_OPERATE'),

        ('TOUR_GUIDE', 'ATTENDANCE_OPERATE'),
        ('TOUR_OPERATOR_STAFF', 'ATTENDANCE_OPERATE'),
        ('TEACHER', 'ATTENDANCE_OPERATE'),
        ('SCHOOL_REPRESENTATIVE', 'ATTENDANCE_OPERATE'),
        ('PARENT', 'ATTENDANCE_OPERATE')
),
merged AS (
    SELECT
        r.id,
        COALESCE(
            (
                SELECT jsonb_agg(to_jsonb(code) ORDER BY code)
                FROM (
                    SELECT DISTINCT code
                    FROM (
                        SELECT jsonb_array_elements_text(COALESCE(r.permissions, '[]'::jsonb)) AS code
                        UNION ALL
                        SELECT g.perm
                        FROM grants g
                        WHERE g.role_code = r.code
                    ) u
                ) d
            ),
            '[]'::jsonb
        ) AS permissions
    FROM roles r
    WHERE r.code IN (SELECT DISTINCT role_code FROM grants)
)
UPDATE roles r
SET
    permissions = m.permissions,
    updated_at = NOW()
FROM merged m
WHERE r.id = m.id
  AND r.permissions IS DISTINCT FROM m.permissions;
