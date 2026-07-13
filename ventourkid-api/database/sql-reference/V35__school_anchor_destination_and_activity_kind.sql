-- V35 — Điểm-neo đón/trả học sinh của trường (ADR-BOOKING-student-pickup-dropoff-and-school-anchor).
-- ddl-auto: none → thêm cột TAY. Idempotent. Chạy xong RESTART BE.
--
-- Sau restart, SchoolAnchorBackfillRunner tự tạo cho MỌI trường: 1 destination-neo (school_id trỏ
-- về trường, giữ toạ độ) + 2 activity hệ thống PICKUP/DROPOFF ("Đón/Trả học sinh tại [trường]").
-- Không cần seed activity/destination bằng SQL — runner sinh UUID và bảo đảm idempotent.

-- Destination: cột school_id đánh dấu destination-neo (điểm đón/trả của trường, không phải điểm đối tác).
ALTER TABLE destinations ADD COLUMN IF NOT EXISTS school_id UUID;
CREATE INDEX IF NOT EXISTS idx_destinations_school_id ON destinations (school_id);

-- Activity: cột kind phân loại NORMAL (danh mục) vs PICKUP/DROPOFF (activity hệ thống đón/trả).
ALTER TABLE activity_templates ADD COLUMN IF NOT EXISTS kind VARCHAR(20) NOT NULL DEFAULT 'NORMAL';
