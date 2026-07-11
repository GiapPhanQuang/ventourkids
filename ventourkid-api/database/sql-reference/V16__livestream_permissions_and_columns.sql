-- ============================================================
-- V16__livestream_permissions_and_columns.sql
-- Thêm permission Livestream + cột title/description
-- Tác giả: KTBMS-MEDIA-IMP-001
-- ============================================================

-- 1. Thêm cột title và description vào livestream_sessions (nếu chưa có)
ALTER TABLE livestream_sessions
    ADD COLUMN IF NOT EXISTS title       VARCHAR(255),
    ADD COLUMN IF NOT EXISTS description TEXT;

-- 2. Thêm permission LIVESTREAM_VIEW và LIVESTREAM_MANAGE
INSERT INTO permissions (id, code, name, description, created_at, updated_at)
VALUES
    ('10000000-0000-4000-8000-000000000016', 'LIVESTREAM_VIEW',   'View livestream',   'Watch live tour streams', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000017', 'LIVESTREAM_MANAGE', 'Manage livestream', 'Start and stop live tour streams', NOW(), NOW())
ON CONFLICT (code) DO NOTHING;

-- 3. Grant permissions cho các role
WITH grants(role_code, permission_code) AS (
    VALUES
        -- ADMIN: xem và quản lý
        ('ADMIN',              'LIVESTREAM_VIEW'),
        ('ADMIN',              'LIVESTREAM_MANAGE'),
        -- TOUR_MANAGER: xem và quản lý
        ('TOUR_MANAGER',       'LIVESTREAM_VIEW'),
        ('TOUR_MANAGER',       'LIVESTREAM_MANAGE'),
        -- TOUR_OPERATOR_STAFF: chỉ xem
        ('TOUR_OPERATOR_STAFF','LIVESTREAM_VIEW'),
        -- SCHOOL_REPRESENTATIVE: chỉ xem
        ('SCHOOL_REPRESENTATIVE', 'LIVESTREAM_VIEW'),
        -- TEACHER: chỉ xem
        ('TEACHER',            'LIVESTREAM_VIEW'),
        -- SALES_STAFF: chỉ xem
        ('SALES_STAFF',        'LIVESTREAM_VIEW'),
        -- TOUR_GUIDE: quản lý (start/stop)
        ('TOUR_GUIDE',         'LIVESTREAM_MANAGE'),
        -- PARENT: chỉ xem
        ('PARENT',             'LIVESTREAM_VIEW')
)
INSERT INTO role_permissions (role_id, permission_id, granted_at)
SELECT r.id, p.id, NOW()
FROM grants g
JOIN roles r ON r.code = g.role_code
JOIN permissions p ON p.code = g.permission_code
ON CONFLICT (role_id, permission_id) DO NOTHING;
