-- V57: Grant incident permissions on roles.permissions jsonb (JWT source of truth).
-- V42 seeded role_permissions only; AccountPermissionRepository reads roles.permissions.

CREATE OR REPLACE FUNCTION merge_role_permissions(role_code text, new_codes text[])
RETURNS void
LANGUAGE plpgsql
AS $$
BEGIN
    UPDATE roles
    SET permissions = (
        SELECT COALESCE(jsonb_agg(DISTINCT code ORDER BY code), '[]'::jsonb)
        FROM (
            SELECT jsonb_array_elements_text(COALESCE(permissions, '[]'::jsonb)) AS code
            FROM roles
            WHERE code = role_code
            UNION
            SELECT unnest(new_codes)
        ) merged
    ),
    updated_at = NOW()
    WHERE code = role_code;
END;
$$;

SELECT merge_role_permissions('TOUR_GUIDE', ARRAY['INCIDENT_REPORT', 'INCIDENT_VIEW']);
SELECT merge_role_permissions('TEACHER', ARRAY['INCIDENT_REPORT', 'INCIDENT_VIEW']);
SELECT merge_role_permissions('PARENT', ARRAY['INCIDENT_VIEW_CHILD']);
SELECT merge_role_permissions('TOUR_MANAGER', ARRAY['INCIDENT_VIEW', 'INCIDENT_VIEW_CHILD', 'INCIDENT_MANAGE']);
SELECT merge_role_permissions('TOUR_OPERATOR_STAFF', ARRAY['INCIDENT_VIEW']);
SELECT merge_role_permissions('ADMIN', ARRAY['INCIDENT_REPORT', 'INCIDENT_VIEW', 'INCIDENT_VIEW_CHILD', 'INCIDENT_MANAGE']);

DROP FUNCTION merge_role_permissions(text, text[]);
