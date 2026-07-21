-- V43 — Resource Management registries (ADR-RESOURCE-01..04 + 00). Idempotent.
-- Chạy tay trên dev DB rồi RESTART BE (ddl-auto:none). V42 cao nhất; V43=resource, V44=operation-plan.

-- ============================================================
-- 1. Tour Guide: mở rộng bảng có sẵn (V5) — ADR-RESOURCE-01
-- ============================================================
CREATE SEQUENCE IF NOT EXISTS tour_guide_code_seq START 1;

-- guide_code có DEFAULT bằng chính sequence dùng ở TourGuideServiceImpl.register() — không chỉ để
-- backfill: bảo vệ MỌI đường insert khác (vd. AccountManagementService khi gán role TOUR_GUIDE tạo
-- profile trực tiếp, không qua registry) khỏi vi phạm NOT NULL sau khi cột được siết NOT NULL bên dưới.
ALTER TABLE public.tour_guide_profiles
    ADD COLUMN IF NOT EXISTS guide_code  varchar(20)
        DEFAULT ('TG-' || LPAD(nextval('tour_guide_code_seq')::text, 4, '0')),
    ADD COLUMN IF NOT EXISTS license_url varchar(500),
    ADD COLUMN IF NOT EXISTS status      varchar(20) NOT NULL DEFAULT 'ACTIVE';

-- Backfill guide_code cho row cũ trước khi siết NOT NULL/UNIQUE
UPDATE public.tour_guide_profiles
   SET guide_code = 'TG-' || LPAD(nextval('tour_guide_code_seq')::text, 4, '0')
 WHERE guide_code IS NULL;

ALTER TABLE public.tour_guide_profiles ALTER COLUMN guide_code SET NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS ux_tour_guide_profiles_guide_code
    ON public.tour_guide_profiles (guide_code);
ALTER TABLE public.tour_guide_profiles DROP CONSTRAINT IF EXISTS ck_tour_guide_profiles_status;
ALTER TABLE public.tour_guide_profiles
    ADD CONSTRAINT ck_tour_guide_profiles_status CHECK (status IN ('ACTIVE','INACTIVE'));

-- ============================================================
-- 2. Transport Provider — ADR-RESOURCE-02
-- ============================================================
CREATE TABLE IF NOT EXISTS public.transport_providers (
    id                       uuid PRIMARY KEY,
    name                     varchar(200) NOT NULL,
    contact_person_full_name varchar(200),
    contact_person_gender    varchar(10),
    contact                  varchar(200),
    address                  varchar(500),
    status                   varchar(20)  NOT NULL DEFAULT 'ACTIVE',
    created_at               timestamptz  NOT NULL,
    updated_at               timestamptz  NOT NULL,
    CONSTRAINT ck_transport_providers_status CHECK (status IN ('ACTIVE','INACTIVE'))
);

-- ============================================================
-- 3. Vehicle Type + Vehicle — ADR-RESOURCE-03
-- ============================================================
CREATE TABLE IF NOT EXISTS public.vehicle_types (
    id                 uuid PRIMARY KEY,
    name               varchar(100) NOT NULL UNIQUE,
    capacity           integer      NOT NULL CHECK (capacity > 0),
    last_updated_price numeric(14, 2),
    created_at         timestamptz  NOT NULL,
    updated_at         timestamptz  NOT NULL
);

CREATE TABLE IF NOT EXISTS public.vehicles (
    id              uuid PRIMARY KEY,
    plate_number    varchar(20)  NOT NULL UNIQUE,
    vehicle_type_id uuid         NOT NULL REFERENCES public.vehicle_types (id),
    provider_id     uuid         NOT NULL REFERENCES public.transport_providers (id),
    status          varchar(20)  NOT NULL DEFAULT 'ACTIVE',
    created_at      timestamptz  NOT NULL,
    updated_at      timestamptz  NOT NULL,
    CONSTRAINT ck_vehicles_status CHECK (status IN ('ACTIVE','INACTIVE'))
);
CREATE INDEX IF NOT EXISTS idx_vehicles_provider ON public.vehicles (provider_id);
CREATE INDEX IF NOT EXISTS idx_vehicles_type     ON public.vehicles (vehicle_type_id);

-- ============================================================
-- 4. Tracker — ADR-RESOURCE-04
-- ============================================================
CREATE TABLE IF NOT EXISTS public.trackers (
    id          uuid PRIMARY KEY,
    device_code varchar(50) NOT NULL UNIQUE,
    status      varchar(20) NOT NULL DEFAULT 'AVAILABLE',
    created_at  timestamptz NOT NULL,
    updated_at  timestamptz NOT NULL,
    CONSTRAINT ck_trackers_status CHECK (status IN ('AVAILABLE','MAINTENANCE','LOST','RETIRED'))
);

-- ============================================================
-- 5. Permission (ADR-RESOURCE-00 admin-first). Seed ADMIN; TM/Operator cấp runtime qua Role & Permission.
--    (Bỏ comment khối grant TM/OPERATOR bên dưới nếu muốn dùng ngay khi test.)
-- ============================================================
INSERT INTO public.permissions (id, code, name, description, created_at, updated_at)
VALUES
    ('10000000-0000-4000-8000-000000000301', 'TOURGUIDE_VIEW', 'View tour guides', 'Xem danh bạ HDV.', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000302', 'TOURGUIDE_MANAGE', 'Manage tour guides', 'Đăng ký/sửa/activate HDV.', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000303', 'TRANSPORT_PROVIDER_VIEW', 'View transport providers', 'Xem nhà xe.', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000304', 'TRANSPORT_PROVIDER_MANAGE', 'Manage transport providers', 'CRUD nhà xe.', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000305', 'VEHICLE_VIEW', 'View vehicles', 'Xem xe + loại xe.', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000306', 'VEHICLE_MANAGE', 'Manage vehicles', 'CRUD xe + loại xe.', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000307', 'TRACKER_VIEW', 'View trackers', 'Xem thiết bị GPS.', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000308', 'TRACKER_MANAGE', 'Manage trackers', 'Đăng ký/đổi trạng thái thiết bị.', NOW(), NOW())
ON CONFLICT (code) DO NOTHING;

WITH grants(role_code, permission_code) AS (
    VALUES
        ('ADMIN', 'TOURGUIDE_VIEW'), ('ADMIN', 'TOURGUIDE_MANAGE'),
        ('ADMIN', 'TRANSPORT_PROVIDER_VIEW'), ('ADMIN', 'TRANSPORT_PROVIDER_MANAGE'),
        ('ADMIN', 'VEHICLE_VIEW'), ('ADMIN', 'VEHICLE_MANAGE'),
        ('ADMIN', 'TRACKER_VIEW'), ('ADMIN', 'TRACKER_MANAGE')
        -- , ('TOUR_MANAGER','TOURGUIDE_VIEW'), ('TOUR_MANAGER','TOURGUIDE_MANAGE')
        -- , ('TOUR_MANAGER','TRANSPORT_PROVIDER_VIEW'), ('TOUR_MANAGER','TRANSPORT_PROVIDER_MANAGE')
        -- , ('TOUR_MANAGER','VEHICLE_VIEW'), ('TOUR_MANAGER','VEHICLE_MANAGE')
        -- , ('TOUR_MANAGER','TRACKER_VIEW'), ('TOUR_MANAGER','TRACKER_MANAGE')
        -- , ('TOUR_OPERATOR_STAFF','TOURGUIDE_VIEW'), ('TOUR_OPERATOR_STAFF','TRANSPORT_PROVIDER_VIEW')
        -- , ('TOUR_OPERATOR_STAFF','VEHICLE_VIEW'), ('TOUR_OPERATOR_STAFF','TRACKER_VIEW')
)
INSERT INTO public.role_permissions (role_id, permission_id, granted_at)
SELECT r.id, p.id, NOW()
FROM grants g
JOIN public.roles r ON r.code = g.role_code
JOIN public.permissions p ON p.code = g.permission_code
ON CONFLICT (role_id, permission_id) DO NOTHING;
