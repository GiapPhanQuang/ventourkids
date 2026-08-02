-- V75__teacher_mobile_face_media_livestream_incident_permissions.sql
-- Allow authenticated TEACHER mobile accounts to enroll student faces,
-- upload/view tour media, watch livestreams, and report incidents.
-- Parent grants from previous migrations remain unchanged.
-- Safe to re-run: only inserts missing permission codes/capabilities.

WITH grants(role_code, perm) AS (
    VALUES
        ('TEACHER', 'FACE_ENROLLMENT_CAPTURE'),
        ('TEACHER', 'MEDIA_UPLOAD'),
        ('TEACHER', 'MEDIA_VIEW'),
        ('TEACHER', 'LIVESTREAM_VIEW'),
        ('TEACHER', 'INCIDENT_REPORT'),
        ('TEACHER', 'INCIDENT_VIEW'),
        ('TEACHER', 'ATTENDANCE_OPERATE')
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

UPDATE trip_field_grants
SET
    capabilities = COALESCE(capabilities, '[]'::jsonb) || '["FACE_ENROLLMENT_CAPTURE"]'::jsonb
WHERE participant_role = 'TEACHER'
  AND COALESCE(capabilities, '[]'::jsonb)::text NOT LIKE '%FACE_ENROLLMENT_CAPTURE%';
