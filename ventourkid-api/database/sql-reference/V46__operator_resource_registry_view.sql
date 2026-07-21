-- V43 seed resource-management registries (tour-guide/transport-provider/vehicle/tracker) ADMIN-only
-- theo comment "bỏ comment khối grant TM/OPERATOR bên dưới nếu muốn dùng ngay khi test" — chưa ai
-- bỏ comment. Phát hiện 2026-07-20 khi build Operation Plan FE: operator/TM KHÔNG có *_VIEW nên các
-- dropdown "gán HDV/xe/tracker thật từ danh sách" ở workspace (EDS-002 §7, gọi GET /tour-guides,
-- /vehicles, /trackers) sẽ 403 với chính actor cần dùng nó nhất. Cấp VIEW cho 2 role vận hành.
--
-- Operator còn được cấp thêm VEHICLE_MANAGE/TRACKER_MANAGE (quyết định BA 2026-07-20): operator là
-- người trực tiếp nhận thông tin từ nhà xe, cần tự thêm xe/tracker chưa có trong hệ thống ngay khi
-- làm việc, không chờ admin. TOURGUIDE_MANAGE/TRANSPORT_PROVIDER_MANAGE vẫn admin-only (liên quan
-- quan hệ nhà cung cấp/nhân sự, không phải việc operator tự làm hàng ngày).
WITH grants(role_code, permission_code) AS (
    VALUES
        ('TOUR_OPERATOR_STAFF', 'TOURGUIDE_VIEW'),
        ('TOUR_OPERATOR_STAFF', 'TRANSPORT_PROVIDER_VIEW'),
        ('TOUR_OPERATOR_STAFF', 'VEHICLE_VIEW'),
        ('TOUR_OPERATOR_STAFF', 'VEHICLE_MANAGE'),
        ('TOUR_OPERATOR_STAFF', 'TRACKER_VIEW'),
        ('TOUR_OPERATOR_STAFF', 'TRACKER_MANAGE'),
        ('TOUR_MANAGER', 'TOURGUIDE_VIEW'),
        ('TOUR_MANAGER', 'TRANSPORT_PROVIDER_VIEW'),
        ('TOUR_MANAGER', 'VEHICLE_VIEW'),
        ('TOUR_MANAGER', 'TRACKER_VIEW')
)
INSERT INTO public.role_permissions (role_id, permission_id, granted_at)
SELECT r.id, p.id, NOW()
FROM grants g
JOIN public.roles r ON r.code = g.role_code
JOIN public.permissions p ON p.code = g.permission_code
ON CONFLICT (role_id, permission_id) DO NOTHING;
