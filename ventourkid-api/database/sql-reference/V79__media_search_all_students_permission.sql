-- V79__media_search_all_students_permission.sql
-- Newsfeed cho phép lọc media theo học sinh. Giáo viên / hướng dẫn viên / điều hành được
-- tìm mọi học sinh trong tour; phụ huynh KHÔNG có quyền này nên backend chỉ trả media của
-- chính con họ (MED-022). RbacBootstrapRunner chỉ seed khi bảng roles rỗng, nên DB đang
-- chạy cần migration này.
-- Safe to re-run: chỉ thêm code còn thiếu vào roles.permissions.

WITH grants(role_code, perm) AS (
    VALUES
        ('ADMIN', 'MEDIA_SEARCH_ALL_STUDENTS'),
        ('TEACHER', 'MEDIA_SEARCH_ALL_STUDENTS'),
        ('TOUR_GUIDE', 'MEDIA_SEARCH_ALL_STUDENTS'),
        ('TOUR_MANAGER', 'MEDIA_SEARCH_ALL_STUDENTS'),
        ('TOUR_OPERATOR_STAFF', 'MEDIA_SEARCH_ALL_STUDENTS')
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

-- Lọc newsfeed theo checkpoint / hoạt động chạy trên tour_media; thêm index cho hai cột lọc mới.
CREATE INDEX IF NOT EXISTS idx_tour_media_tour_checkpoint
    ON tour_media (tour_id, checkpoint_id)
    WHERE checkpoint_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_tour_media_tour_activity
    ON tour_media (tour_id, activity_id)
    WHERE activity_id IS NOT NULL;
