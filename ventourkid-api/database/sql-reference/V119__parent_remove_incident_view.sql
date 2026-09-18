-- PARENT tour incident list is scoped via INCIDENT_VIEW_CHILD (+ empty affected = general tour events).
-- INCIDENT_VIEW on PARENT incorrectly disables that filter.

UPDATE roles
SET permissions = (
    SELECT COALESCE(jsonb_agg(to_jsonb(p)), '[]'::jsonb)
    FROM jsonb_array_elements_text(permissions) AS t(p)
    WHERE p <> 'INCIDENT_VIEW'
)
WHERE code = 'PARENT'
  AND permissions ? 'INCIDENT_VIEW';

UPDATE roles
SET permissions = permissions || '["INCIDENT_VIEW_CHILD"]'::jsonb
WHERE code = 'PARENT'
  AND NOT (permissions ? 'INCIDENT_VIEW_CHILD');
