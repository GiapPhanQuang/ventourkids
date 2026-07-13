-- V20 — Kênh booking OFFLINE + profile đại diện trường "managed" (ADR-ALT-01/02).
-- ⚠️ LỖI THỜI MỘT PHẦN: từ merge origin/dev 2026-07-12 ddl-auto đã đổi update → none,
-- nên phần (1) không còn được Hibernate tự tạo. Dùng V33 (gộp toàn bộ, idempotent) thay file này.

-- (1) Cột mới (ddl-auto tự tạo — liệt kê để đối chiếu):
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS channel VARCHAR(20) NOT NULL DEFAULT 'ONLINE';
ALTER TABLE school_representative_profiles ADD COLUMN IF NOT EXISTS created_by_account_id UUID;
ALTER TABLE booking_versions ADD COLUMN IF NOT EXISTS decision_source VARCHAR(30);
ALTER TABLE booking_versions ADD COLUMN IF NOT EXISTS decision_note VARCHAR(1000);
ALTER TABLE booking_versions ADD COLUMN IF NOT EXISTS decided_at TIMESTAMPTZ;

-- (2) ⚠️ BẮT BUỘC CHẠY TAY — ddl-auto không nới ràng buộc:
ALTER TABLE school_representative_profiles ALTER COLUMN account_id DROP NOT NULL;

-- (3) Backfill audit cho version cũ đã rời SENT (đều là kênh ONLINE):
UPDATE booking_versions SET decision_source = 'SCHOOL_ONLINE'
WHERE status IN ('ACCEPTED', 'VOID') AND decision_source IS NULL;
