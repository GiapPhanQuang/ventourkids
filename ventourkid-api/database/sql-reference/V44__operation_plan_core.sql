-- V44 — Operation Plan core (ADR-OPPLAN-state-machine-and-seed / operator-self-claim). Idempotent.
-- Chạy tay trên dev DB rồi RESTART BE (ddl-auto:none). Số V: V42 cao nhất tại 2026-07-19; resource-management nhắm V43.
--
-- Slice ĐANG CODE ở đợt này: booking_itinerary_items (+title/description/sort_order) + operation_checkpoints
--   + seed itinerary→checkpoints + read API + permission OPERATIONPLAN_VIEW/MANAGE.
-- Các bảng operation_vehicles/groups/prep_tasks + mở rộng status/lead + status_history: schema tạo sẵn ở đây,
--   CODE (state machine/self-claim/READY/CRUD) làm ở các đợt sau (EDS-002).

-- ============================================================
-- 0. Dọn 2 bảng trùng TÊN với schema cũ (dev khác tạo trực tiếp trên Supabase cho tính năng GPS
--    tracking, KHÔNG qua migration trong repo — phát hiện 2026-07-20 khi chạy V44 lần đầu, lỗi
--    "column sort_order does not exist"). Đã xác nhận với dev đó: được phép DROP, thay bằng thiết
--    kế operation_plan_core này ("có vấn đề gì tính sau").
--    Phạm vi ĐÃ RÀ KỸ (grep FK 2 chiều trên supabase_backup03.sql) — CHỈ 2 bảng này trùng tên với
--    bất kỳ CREATE TABLE nào bên dưới; operation_checkpoint_events/operation_staff_assignments/
--    operation_tracking_policies/operation_vehicle_rosters/vehicle_journeys/tracker_assignments/
--    telemetry_events/latest_tracker_locations/tracking_* KHÔNG trùng tên gì, KHÔNG đụng tới.
--    CASCADE chỉ xoá 6 FK constraint trỏ vào 2 bảng này (trên operation_checkpoint_events,
--    tracking_eta_snapshots, attendance_sessions, vehicle_journeys, tracker_assignments,
--    operation_vehicle_rosters) — các bảng đó và dữ liệu riêng (kể cả attendance_sessions, tính
--    năng thật của team khác) KHÔNG bị xoá, chỉ mất link cũ. Checkpoint/vehicle của các
--    operation_plans hiện có sẽ tự seed lại qua seedCheckpointsIfEmpty/seedVehiclesIfEmpty
--    (OperationPlanServiceImpl.ensureForConfirmedBooking) lần tới hợp đồng ký lại hoặc roster
--    import chạy lại cho booking đó — không tự động ngay, chấp nhận được vì đều là data test.
-- ============================================================
DROP TABLE IF EXISTS public.operation_checkpoints CASCADE;
DROP TABLE IF EXISTS public.operation_vehicles CASCADE;

-- ============================================================
-- 1. Booking itinerary alignment (align với tour_package_itinerary_item — BOOKING-EDS-001 §5.4c)
-- ============================================================
ALTER TABLE public.booking_itinerary_items
    ADD COLUMN IF NOT EXISTS title       varchar(200),
    ADD COLUMN IF NOT EXISTS description text,
    ADD COLUMN IF NOT EXISTS sort_order  integer NOT NULL DEFAULT 0;

-- ============================================================
-- 2. Nâng operation_plans: planned_date / roster_locked_at / lead + mở rộng status (§3.4)
-- ============================================================
ALTER TABLE public.operation_plans
    ADD COLUMN IF NOT EXISTS planned_date date,
    ADD COLUMN IF NOT EXISTS roster_locked_at timestamptz,
    ADD COLUMN IF NOT EXISTS lead_operator_staff_profile_id uuid;

UPDATE public.operation_plans op
   SET planned_date = b.desired_tour_date
  FROM public.bookings b
 WHERE b.id = op.booking_id AND op.planned_date IS NULL;

-- Thứ tự BẮT BUỘC: drop constraint cũ (4 giá trị, không có READY) TRƯỚC khi đổi dữ liệu
-- LOCKED→READY — đổi trước sẽ tự vi phạm constraint cũ đang còn hiệu lực (đã xảy ra thật khi chạy).
ALTER TABLE public.operation_plans DROP CONSTRAINT IF EXISTS operation_plans_status_check;
UPDATE public.operation_plans SET status = 'READY' WHERE status = 'LOCKED';
ALTER TABLE public.operation_plans
    ADD CONSTRAINT operation_plans_status_check CHECK (status IN
    ('PENDING_PLANNING','PLANNING','IN_REVIEW','APPROVED','READY','IN_PROGRESS','COMPLETED','CANCELLED'));

-- ============================================================
-- 3. operation_checkpoints (seed từ booking_itinerary_items) — CODE đợt này
-- ============================================================
CREATE TABLE IF NOT EXISTS public.operation_checkpoints (
    id                uuid PRIMARY KEY,
    operation_plan_id uuid NOT NULL REFERENCES public.operation_plans(id) ON DELETE CASCADE,
    sort_order        integer NOT NULL DEFAULT 0,
    kind              varchar(20) NOT NULL DEFAULT 'NORMAL',
    activity_id       uuid,
    name              varchar(200) NOT NULL,
    description       text,
    planned_start     timestamptz,
    planned_end       timestamptz,
    latitude          double precision,
    longitude         double precision,
    created_at        timestamptz NOT NULL,
    updated_at        timestamptz NOT NULL,
    CONSTRAINT ck_operation_checkpoints_kind CHECK (kind IN ('NORMAL','PICKUP','DROPOFF','MEAL'))
);
CREATE INDEX IF NOT EXISTS idx_operation_checkpoints_plan_sort
    ON public.operation_checkpoints (operation_plan_id, sort_order);

-- ============================================================
-- 4. Schema các bảng core còn lại (tạo sẵn; CODE ở đợt sau — EDS-002 §2)
-- ============================================================
CREATE TABLE IF NOT EXISTS public.operation_vehicles (
    id uuid PRIMARY KEY,
    operation_plan_id uuid NOT NULL REFERENCES public.operation_plans(id) ON DELETE CASCADE,
    vehicle_type varchar(100) NOT NULL,
    vehicle_id uuid,
    seat_capacity integer,
    plate_number varchar(20),
    driver_name varchar(150),
    driver_phone varchar(20),
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_operation_vehicles_plan ON public.operation_vehicles (operation_plan_id);

CREATE TABLE IF NOT EXISTS public.operation_groups (
    id uuid PRIMARY KEY,
    operation_plan_id uuid NOT NULL REFERENCES public.operation_plans(id) ON DELETE CASCADE,
    name varchar(120) NOT NULL,
    operation_vehicle_id uuid REFERENCES public.operation_vehicles(id) ON DELETE SET NULL,
    tour_guide_profile_id uuid,
    teacher_name varchar(150),
    teacher_phone varchar(20),
    tracker_device_code varchar(50),
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_operation_groups_plan ON public.operation_groups (operation_plan_id);

ALTER TABLE public.booking_roster_students
    ADD COLUMN IF NOT EXISTS operation_group_id uuid;
ALTER TABLE public.booking_roster_students DROP CONSTRAINT IF EXISTS fk_brs_operation_group;
ALTER TABLE public.booking_roster_students
    ADD CONSTRAINT fk_brs_operation_group
    FOREIGN KEY (operation_group_id) REFERENCES public.operation_groups(id) ON DELETE SET NULL;

CREATE TABLE IF NOT EXISTS public.operation_prep_tasks (
    id uuid PRIMARY KEY,
    operation_plan_id uuid NOT NULL REFERENCES public.operation_plans(id) ON DELETE CASCADE,
    title varchar(200) NOT NULL,
    description varchar(1000),
    category varchar(30),
    quantity integer,
    status varchar(20) NOT NULL DEFAULT 'TODO',
    source varchar(20) NOT NULL DEFAULT 'MANUAL',
    source_service_item_id uuid,
    important boolean NOT NULL DEFAULT false,
    due_offset_days integer,
    assignee_account_id uuid,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    CONSTRAINT ck_operation_prep_tasks_status CHECK (status IN ('TODO','IN_PROGRESS','DONE','NOT_APPLICABLE'))
);
CREATE INDEX IF NOT EXISTS idx_operation_prep_tasks_plan ON public.operation_prep_tasks (operation_plan_id, status);

CREATE TABLE IF NOT EXISTS public.operation_plan_status_history (
    id uuid PRIMARY KEY,
    operation_plan_id uuid NOT NULL REFERENCES public.operation_plans(id) ON DELETE CASCADE,
    from_status varchar(40),
    to_status varchar(40) NOT NULL,
    actor_account_id uuid NOT NULL,
    reason varchar(2000),
    occurred_at timestamptz NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_opplan_status_history_plan
    ON public.operation_plan_status_history (operation_plan_id, occurred_at);

-- ============================================================
-- 5. Permission OPERATIONPLAN_* (mẫu V39 catalog). Cấp cho staff vận hành để test được ngay.
-- ============================================================
INSERT INTO public.permissions (id, code, name, description, created_at, updated_at)
VALUES
    ('10000000-0000-4000-8000-000000000201', 'OPERATIONPLAN_VIEW', 'View operation plans', 'Xem kế hoạch vận hành + checkpoint/nhóm/xe.', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000202', 'OPERATIONPLAN_MANAGE', 'Manage operation plans', 'Claim/sửa/submit/lock kế hoạch vận hành.', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000203', 'OPERATIONPLAN_APPROVE', 'Approve operation plans', 'Duyệt/trả lại/override lead kế hoạch vận hành.', NOW(), NOW())
ON CONFLICT (code) DO NOTHING;

WITH grants(role_code, permission_code) AS (
    VALUES
        ('TOUR_OPERATOR_STAFF', 'OPERATIONPLAN_VIEW'),
        ('TOUR_OPERATOR_STAFF', 'OPERATIONPLAN_MANAGE'),
        ('TOUR_MANAGER', 'OPERATIONPLAN_VIEW'),
        ('TOUR_MANAGER', 'OPERATIONPLAN_APPROVE'),
        ('ADMIN', 'OPERATIONPLAN_VIEW'),
        ('ADMIN', 'OPERATIONPLAN_MANAGE'),
        ('ADMIN', 'OPERATIONPLAN_APPROVE')
)
INSERT INTO public.role_permissions (role_id, permission_id, granted_at)
SELECT r.id, p.id, NOW()
FROM grants g
JOIN public.roles r ON r.code = g.role_code
JOIN public.permissions p ON p.code = g.permission_code
ON CONFLICT (role_id, permission_id) DO NOTHING;
