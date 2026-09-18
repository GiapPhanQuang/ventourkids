-- V95__school_rep_media_view_permissions.sql
-- Additive jsonb grants for school representatives to view tour media (school-scoped in services).
-- Safe to re-run: only inserts missing permission codes into roles.permissions.

WITH grants(role_code, perm) AS (
    VALUES
        ('SCHOOL_REPRESENTATIVE', 'MEDIA_VIEW'),
        ('SCHOOL_REPRESENTATIVE', 'MEDIA_SEARCH_ALL_STUDENTS'),
        ('SCHOOL_REPRESENTATIVE', 'TRACKING_VIEW'),
        ('SCHOOL_REPRESENTATIVE', 'LIVESTREAM_VIEW'),
        ('SCHOOL_REPRESENTATIVE', 'ATTENDANCE_OPERATE')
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
