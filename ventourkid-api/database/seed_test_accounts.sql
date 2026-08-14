-- =====================================================================
-- SEED TEST ACCOUNTS — 1 tài khoản cho MỖI role (8 role)
-- =====================================================================
-- Mục đích: tạo nhanh tài khoản test cho cả team, KHÔNG qua màn đăng ký
--           (bỏ qua bước verify email/SĐT). Chạy trực tiếp trên DB dev.
--
-- Đăng nhập bằng EMAIL (hoặc SĐT) + mật khẩu.
--   Mật khẩu CHUNG cho tất cả: 123456
--   Hash BCrypt ($2a$10$, khớp BCryptPasswordEncoder của app).
--
--   | Role                 | Email               | SĐT           |
--   |----------------------|---------------------|---------------|
--   | ADMIN                | admin@test.vn       | +84920000001  |
--   | SALES_STAFF          | sales@test.vn       | +84920000002  |
--   | TOUR_MANAGER         | manager@test.vn     | +84920000003  |
--   | TOUR_OPERATOR_STAFF  | operator@test.vn    | +84920000004  |
--   | TEACHER              | teacher@test.vn     | +84920000005  |
--   | TOUR_GUIDE           | guide@test.vn       | +84920000006  |
--   | PARENT               | parent@test.vn      | +84920000007  |
--   | SCHOOL_REPRESENTATIVE| schoolrep@test.vn   | +84920000008  |
--
-- Idempotent: chạy lại nhiều lần không tạo trùng (ON CONFLICT DO NOTHING theo id/khóa).
-- Không dùng Flyway (ddl-auto:none) — đây là seed thủ công, KHÔNG đánh số V*.
-- =====================================================================

BEGIN;

-- Hash của mật khẩu "123456" (BCrypt cost 10). Dùng chung cho mọi account.
-- (Nếu muốn đổi: sinh hash mới rồi thay ở 8 dòng accounts bên dưới.)

-- ---------------------------------------------------------------------
-- 1) Trường test — cần cho profile của SCHOOL_REPRESENTATIVE (school_id NOT NULL)
-- ---------------------------------------------------------------------
INSERT INTO public.schools (id, name, address_line, phone, email, status, school_code, created_at, updated_at)
VALUES ('a0000000-0000-4000-8000-0000000000ff',
        'Trường Test (Seed)', 'Số 1, Test, Hà Nội', '+84920000000', 'school@test.vn',
        'ACTIVE', 'TEST-SCHOOL-01', now(), now())
ON CONFLICT (id) DO NOTHING;

-- ---------------------------------------------------------------------
-- 2) Accounts (8) — status ACTIVE, auth_provider LOCAL, đã chấp nhận điều khoản
-- ---------------------------------------------------------------------
INSERT INTO public.accounts
    (id, phone_number, email, username, password_hash, full_name, status, auth_provider,
     terms_accepted_at, terms_version, created_at, updated_at)
VALUES
    ('a0000000-0000-4000-8000-000000000001', '+84920000001', 'admin@test.vn',    'admin',    '$2a$10$d4Z5d0r71i5zMQjHXog71uTjI/YqvIeLXQN2rjaukpZw4ix5h8eNu', 'Test Admin',                'ACTIVE', 'LOCAL', now(), '2026', now(), now()),
    ('a0000000-0000-4000-8000-000000000002', '+84920000002', 'sales@test.vn',    'sales',    '$2a$10$d4Z5d0r71i5zMQjHXog71uTjI/YqvIeLXQN2rjaukpZw4ix5h8eNu', 'Test Sales Staff',          'ACTIVE', 'LOCAL', now(), '2026', now(), now()),
    ('a0000000-0000-4000-8000-000000000003', '+84920000003', 'manager@test.vn',  'manager',  '$2a$10$d4Z5d0r71i5zMQjHXog71uTjI/YqvIeLXQN2rjaukpZw4ix5h8eNu', 'Test Tour Manager',         'ACTIVE', 'LOCAL', now(), '2026', now(), now()),
    ('a0000000-0000-4000-8000-000000000004', '+84920000004', 'operator@test.vn', 'operator', '$2a$10$d4Z5d0r71i5zMQjHXog71uTjI/YqvIeLXQN2rjaukpZw4ix5h8eNu', 'Test Tour Operator Staff',  'ACTIVE', 'LOCAL', now(), '2026', now(), now()),
    ('a0000000-0000-4000-8000-000000000005', '+84920000005', 'teacher@test.vn',  'teacher',  '$2a$10$d4Z5d0r71i5zMQjHXog71uTjI/YqvIeLXQN2rjaukpZw4ix5h8eNu', 'Test Teacher',              'ACTIVE', 'LOCAL', now(), '2026', now(), now()),
    ('a0000000-0000-4000-8000-000000000006', '+84920000006', 'guide@test.vn',    'guide',    '$2a$10$d4Z5d0r71i5zMQjHXog71uTjI/YqvIeLXQN2rjaukpZw4ix5h8eNu', 'Test Tour Guide',           'ACTIVE', 'LOCAL', now(), '2026', now(), now()),
    ('a0000000-0000-4000-8000-000000000007', '+84920000007', 'parent@test.vn',   'parent',   '$2a$10$d4Z5d0r71i5zMQjHXog71uTjI/YqvIeLXQN2rjaukpZw4ix5h8eNu', 'Test Parent',               'ACTIVE', 'LOCAL', now(), '2026', now(), now()),
    ('a0000000-0000-4000-8000-000000000008', '+84920000008', 'schoolrep@test.vn','schoolrep','$2a$10$d4Z5d0r71i5zMQjHXog71uTjI/YqvIeLXQN2rjaukpZw4ix5h8eNu', 'Test School Representative', 'ACTIVE', 'LOCAL', now(), '2026', now(), now()),
    ('a0000000-0000-4000-8000-000000000011', '+84920000011', 'loadtest@ventourkids.local', 'loadtest', '$2a$10$d4Z5d0r71i5zMQjHXog71uTjI/YqvIeLXQN2rjaukpZw4ix5h8eNu', 'NFT Load Test User', 'ACTIVE', 'LOCAL', now(), '2026', now(), now()),
    ('a0000000-0000-4000-8000-000000000012', '+84920000012', 'admin@ventourkids.local',    'admin_vk', '$2a$10$d4Z5d0r71i5zMQjHXog71uTjI/YqvIeLXQN2rjaukpZw4ix5h8eNu', 'NFT Admin User',     'ACTIVE', 'LOCAL', now(), '2026', now(), now()),
    ('a0000000-0000-4000-8000-000000000013', '+84920000013', 'guide@ventourkids.local',    'guide_vk', '$2a$10$d4Z5d0r71i5zMQjHXog71uTjI/YqvIeLXQN2rjaukpZw4ix5h8eNu', 'NFT Guide User',     'ACTIVE', 'LOCAL', now(), '2026', now(), now()),
    ('a0000000-0000-4000-8000-000000000014', '+84920000014', 'parent@ventourkids.local',   'parent_vk','$2a$10$d4Z5d0r71i5zMQjHXog71uTjI/YqvIeLXQN2rjaukpZw4ix5h8eNu', 'NFT Parent User',    'ACTIVE', 'LOCAL', now(), '2026', now(), now())
ON CONFLICT (id) DO NOTHING;

-- ---------------------------------------------------------------------
-- 3) Gán role (account_roles) — lấy role_id theo code (an toàn nếu UUID role khác môi trường)
-- ---------------------------------------------------------------------
INSERT INTO public.account_roles (account_id, role_id, assigned_at)
SELECT m.account_id, r.id, now()
FROM (VALUES
    ('a0000000-0000-4000-8000-000000000001'::uuid, 'ADMIN'),
    ('a0000000-0000-4000-8000-000000000002'::uuid, 'SALES_STAFF'),
    ('a0000000-0000-4000-8000-000000000003'::uuid, 'TOUR_MANAGER'),
    ('a0000000-0000-4000-8000-000000000004'::uuid, 'TOUR_OPERATOR_STAFF'),
    ('a0000000-0000-4000-8000-000000000005'::uuid, 'TEACHER'),
    ('a0000000-0000-4000-8000-000000000006'::uuid, 'TOUR_GUIDE'),
    ('a0000000-0000-4000-8000-000000000007'::uuid, 'PARENT'),
    ('a0000000-0000-4000-8000-000000000008'::uuid, 'SCHOOL_REPRESENTATIVE'),
    ('a0000000-0000-4000-8000-000000000011'::uuid, 'PARENT'),
    ('a0000000-0000-4000-8000-000000000012'::uuid, 'ADMIN'),
    ('a0000000-0000-4000-8000-000000000013'::uuid, 'TOUR_GUIDE'),
    ('a0000000-0000-4000-8000-000000000014'::uuid, 'PARENT')
) AS m(account_id, role_code)
JOIN public.roles r ON r.code = m.role_code
ON CONFLICT (account_id, role_id) DO NOTHING;

-- ---------------------------------------------------------------------
-- 4) Profile tương ứng từng role
-- ---------------------------------------------------------------------
INSERT INTO public.admin_profiles (id, account_id, created_at, updated_at)
VALUES ('b0000000-0000-4000-8000-000000000001', 'a0000000-0000-4000-8000-000000000001', now(), now()),
       ('b0000000-0000-4000-8000-000000000012', 'a0000000-0000-4000-8000-000000000012', now(), now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO public.sales_staff_profiles (id, account_id, created_at, updated_at)
VALUES ('b0000000-0000-4000-8000-000000000002', 'a0000000-0000-4000-8000-000000000002', now(), now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO public.tour_manager_profiles (id, account_id, created_at, updated_at)
VALUES ('b0000000-0000-4000-8000-000000000003', 'a0000000-0000-4000-8000-000000000003', now(), now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO public.tour_operator_staff_profiles (id, account_id, created_at, updated_at)
VALUES ('b0000000-0000-4000-8000-000000000004', 'a0000000-0000-4000-8000-000000000004', now(), now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO public.teacher_profiles (id, account_id, created_at, updated_at)
VALUES ('b0000000-0000-4000-8000-000000000005', 'a0000000-0000-4000-8000-000000000005', now(), now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO public.tour_guide_profiles (id, account_id, created_at, updated_at)
VALUES ('b0000000-0000-4000-8000-000000000006', 'a0000000-0000-4000-8000-000000000006', now(), now()),
       ('b0000000-0000-4000-8000-000000000013', 'a0000000-0000-4000-8000-000000000013', now(), now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO public.parent_profiles (id, account_id, created_at, updated_at)
VALUES ('b0000000-0000-4000-8000-000000000007', 'a0000000-0000-4000-8000-000000000007', now(), now()),
       ('b0000000-0000-4000-8000-000000000011', 'a0000000-0000-4000-8000-000000000011', now(), now()),
       ('b0000000-0000-4000-8000-000000000014', 'a0000000-0000-4000-8000-000000000014', now(), now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO public.school_representative_profiles
    (id, account_id, school_id, full_name, position_title, contact_email, contact_phone, created_at, updated_at)
VALUES ('b0000000-0000-4000-8000-000000000008', 'a0000000-0000-4000-8000-000000000008',
        'a0000000-0000-4000-8000-0000000000ff', 'Test School Representative', 'Hiệu phó',
        'schoolrep@test.vn', '+84920000008', now(), now())
ON CONFLICT (id) DO NOTHING;

COMMIT;

-- ---------------------------------------------------------------------
-- Kiểm tra nhanh (chạy riêng nếu muốn):
-- SELECT a.email, a.phone_number, r.code AS role, a.status
-- FROM public.accounts a
-- JOIN public.account_roles ar ON ar.account_id = a.id
-- JOIN public.roles r ON r.id = ar.role_id
-- WHERE a.id::text LIKE 'a0000000-0000-4000-8000-%'
-- ORDER BY r.code;
-- ---------------------------------------------------------------------
