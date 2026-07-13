-- V36 — Slot đón/trả (generic) trong lịch trình gói tour
-- (ADR-BOOKING-student-pickup-dropoff-and-school-anchor, "Lưu ý cho Tour Package" — option B).
-- ddl-auto: none → sửa cột TAY. Idempotent. Chạy xong RESTART BE.
--
-- Package là template TÁI DÙNG cho nhiều trường → không nhét activity đón/trả của một trường cụ thể.
-- Thay vào đó một dòng lịch trình có "kind": NORMAL trỏ activity thật; PICKUP/DROPOFF là slot generic
-- CHỈ mang giờ (activity_id = NULL), sẽ resolve về activity neo của đúng trường theo kind lúc tạo booking.

-- 1) Cột kind phân loại dòng lịch trình. Mặc định NORMAL để backfill các dòng cũ.
ALTER TABLE tour_package_itinerary_item ADD COLUMN IF NOT EXISTS kind VARCHAR(20) NOT NULL DEFAULT 'NORMAL';

-- 2) activity_id trở thành NULLABLE — slot đón/trả generic không trỏ activity nào.
ALTER TABLE tour_package_itinerary_item ALTER COLUMN activity_id DROP NOT NULL;
