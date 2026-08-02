-- V73__parent_mobile_media_incident_permissions.sql
-- Allow authenticated parent mobile accounts to enroll face, upload/view media,
-- and report incidents for their linked student's active trip.
-- Safe to re-run: only inserts missing permission codes into roles.permissions.

WITH grants(role_code, perm) AS (
    VALUES
        ('PARENT', 'MEDIA_UPLOAD'),
        ('PARENT', 'MEDIA_VIEW'),
        ('PARENT', 'INCIDENT_REPORT'),
        ('PARENT', 'INCIDENT_VIEW_CHILD')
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
