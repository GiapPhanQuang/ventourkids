-- SALES_STAFF chưa từng được cấp TOURPACKAGE_VIEW (V39 chỉ cấp cho TOUR_MANAGER/TOUR_OPERATOR_STAFF/ADMIN),
-- nên GET /v1/tour-packages trả 403 khi sale tạo booking OFFLINE muốn chọn gói tour tham khảo — lỗi bị
-- nuốt âm thầm ở frontend (catch rỗng) nên UI chỉ hiện dropdown trống, không báo lỗi.
INSERT INTO role_permissions (role_id, permission_id, granted_at)
SELECT r.id, p.id, NOW()
FROM roles r
JOIN permissions p ON p.code = 'TOURPACKAGE_VIEW'
WHERE r.code = 'SALES_STAFF'
ON CONFLICT (role_id, permission_id) DO NOTHING;
