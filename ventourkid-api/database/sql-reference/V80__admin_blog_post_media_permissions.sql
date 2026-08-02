-- Ensure ADMIN can manage posts/blog content and all media surfaces.
-- Additive only: keeps existing role customizations intact.
WITH grants(role_code, perm) AS (
    VALUES
        ('ADMIN', 'BLOG_MANAGE'),
        ('ADMIN', 'MEDIA_UPLOAD'),
        ('ADMIN', 'MEDIA_VIEW'),
        ('ADMIN', 'MEDIA_MODERATE'),
        ('ADMIN', 'MEDIA_MANAGE'),
        ('ADMIN', 'MEDIA_SEARCH_ALL_STUDENTS')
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
