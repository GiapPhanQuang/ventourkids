-- V33 — Đồng bộ TOÀN BỘ schema luồng booking alternative, chạy tay MỘT LẦN.
--
-- Bối cảnh: origin/dev (51a6910, merge 2026-07-12) đổi ddl-auto: update → none, nên các cột/bảng
-- mà V20/V21 từng ghi chú "ddl-auto tự tạo — liệt kê để đối chiếu" KHÔNG hề được tạo.
-- Triệu chứng: BE crash ngay lúc khởi động (ContractTemplateSeeder chạy countByStatus):
--   ERROR: column ct1_0.status does not exist  (bảng contract_templates)
-- → mọi request sau đó (kể cả login) đều fail vì BE không lên được.
--
-- File này gộp: V20 (1)(3) + V21 (1)(2) + V32 + các phần V17 phải sửa lại (CHECK/index theo
-- status cũ, content NOT NULL) + cột bookings mà V18 đã DROP nhưng entity roster thêm lại.
-- Idempotent — chạy lại an toàn. Chạy xong RESTART BE: seeder tự tạo template mặc định v1.

-- ========== (1) contract_templates — versioned + status (ADR-ALT-03) ==========
ALTER TABLE contract_templates ADD COLUMN IF NOT EXISTS version INT NOT NULL DEFAULT 1;
ALTER TABLE contract_templates ADD COLUMN IF NOT EXISTS status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE';
ALTER TABLE contract_templates ADD COLUMN IF NOT EXISTS created_at TIMESTAMPTZ;
ALTER TABLE contract_templates ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ;
-- content giờ là legacy (nguồn chính = clauses); seeder chèn NULL nên phải nới NOT NULL:
ALTER TABLE contract_templates ALTER COLUMN content DROP NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS ux_contract_templates_name_version
    ON contract_templates (name, version);

CREATE TABLE IF NOT EXISTS contract_template_clauses (
    id          UUID PRIMARY KEY,
    template_id UUID         NOT NULL REFERENCES contract_templates (id),
    sort_order  INT          NOT NULL,
    heading     VARCHAR(200) NOT NULL,
    body        TEXT         NOT NULL,
    editable    BOOLEAN      NOT NULL DEFAULT FALSE,
    required    BOOLEAN      NOT NULL DEFAULT TRUE
);

-- ========== (2) contracts — snapshot điều khoản + vòng đời duyệt-TRƯỚC-ký (ADR-ALT-02/03) ==========
ALTER TABLE contracts ADD COLUMN IF NOT EXISTS template_version INT;
ALTER TABLE contracts ADD COLUMN IF NOT EXISTS clauses   JSONB;
ALTER TABLE contracts ADD COLUMN IF NOT EXISTS variables JSONB;

-- CHECK cũ (V17) chỉ cho DRAFT/SUBMITTED/APPROVED/REJECTED → drop, map dữ liệu cũ, tạo lại.
-- Thứ tự bắt buộc: drop check TRƯỚC khi UPDATE (giá trị mới vi phạm check cũ).
ALTER TABLE contracts DROP CONSTRAINT IF EXISTS ck_contracts_status;
UPDATE contracts SET status = 'PENDING_REVIEW' WHERE status = 'SUBMITTED';
UPDATE contracts SET status = 'SIGNED'         WHERE status = 'APPROVED';
ALTER TABLE contracts ADD CONSTRAINT ck_contracts_status CHECK (status IN (
    'DRAFT', 'PENDING_REVIEW', 'APPROVED_FOR_SIGNING', 'SIGNED', 'REJECTED'
));

-- Partial unique index "1 contract active / booking_version" cũng lọc theo status cũ → tạo lại:
DROP INDEX IF EXISTS idx_contracts_one_active_per_version;
CREATE UNIQUE INDEX idx_contracts_one_active_per_version
    ON contracts (booking_version_id)
    WHERE status IN ('DRAFT', 'PENDING_REVIEW', 'APPROVED_FOR_SIGNING', 'SIGNED');

-- ========== (3) bookings — channel (ADR-ALT-01) + cột party/roster ==========
-- school_id/academic_year/tour_request_id: V18 từng DROP (legacy), entity origin/dev thêm lại
-- (RosterAuthorizationService authorize theo bookings.school_id) nhưng không có SQL re-add.
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS channel VARCHAR(20) NOT NULL DEFAULT 'ONLINE';
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS school_id UUID;
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS academic_year VARCHAR(20);
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS tour_request_id UUID;
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS confirmed_by_profile_id UUID;
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS confirmed_at TIMESTAMPTZ;
CREATE INDEX IF NOT EXISTS idx_bookings_school_id ON bookings (school_id);

-- ========== (4) school_representative_profiles — trường managed (ADR-ALT-01, V20) ==========
ALTER TABLE school_representative_profiles ADD COLUMN IF NOT EXISTS created_by_account_id UUID;
-- ⚠️ Trial chờ auth-dev sign-off: seat không account (sale tạo hộ trường offline).
ALTER TABLE school_representative_profiles ALTER COLUMN account_id DROP NOT NULL;

-- ========== (5) booking_versions — audit quyết định (ADR-ALT-01, V20) ==========
ALTER TABLE booking_versions ADD COLUMN IF NOT EXISTS decision_source VARCHAR(30);
ALTER TABLE booking_versions ADD COLUMN IF NOT EXISTS decision_note   VARCHAR(1000);
ALTER TABLE booking_versions ADD COLUMN IF NOT EXISTS decided_at      TIMESTAMPTZ;
UPDATE booking_versions SET decision_source = 'SCHOOL_ONLINE'
WHERE status IN ('ACCEPTED', 'VOID') AND decision_source IS NULL;

-- ========== (6) backfill bookings.school_id từ seat (= V32, để tiện chạy 1 file) ==========
UPDATE bookings b
SET school_id = p.school_id
FROM school_representative_profiles p
WHERE b.school_representative_profile_id = p.id
  AND b.school_id IS NULL;
