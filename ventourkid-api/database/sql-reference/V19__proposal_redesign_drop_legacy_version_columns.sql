-- Reference-only (Hibernate ddl-auto:update, không tự động áp dụng SQL này).
-- Chạy thủ công 1 lần trên DB dev sau khi cập nhật BookingVersion (proposal redesign 2026-07-06).
--
-- Bối cảnh: BookingVersion bỏ paymentDueDate/proposalValidUntil và đổi paymentTerms → otherInfo.
-- ddl-auto:update chỉ THÊM cột mới (deposit_percent, number_of_vehicles, vehicle_type, other_info),
-- KHÔNG drop/nới lỏng các cột NOT NULL cũ — nên payment_due_date/proposal_valid_until (NOT NULL)
-- vẫn còn trong bảng và sẽ chặn INSERT booking_versions mới. Drop chúng đi.

ALTER TABLE booking_versions DROP COLUMN IF EXISTS payment_due_date;
ALTER TABLE booking_versions DROP COLUMN IF EXISTS proposal_valid_until;
-- payment_terms (cũ) nullable, không chặn insert — drop tuỳ chọn để dọn (other_info thay thế):
ALTER TABLE booking_versions DROP COLUMN IF EXISTS payment_terms;

-- deposit_amount vẫn NOT NULL và vẫn được set (tính từ deposit_percent) — không đổi.
-- Các cột mới deposit_percent/number_of_vehicles/vehicle_type/other_info do ddl-auto tự thêm.
--
-- QUAN TRỌNG: number_of_vehicles là kiểu int (primitive) trong entity — ddl-auto thêm cột mới
-- dạng nullable và KHÔNG backfill, nên các dòng booking_versions CŨ có number_of_vehicles = NULL,
-- gây JpaSystemException "Null value assigned to primitive numberOfVehicles" khi đọc lên. Backfill
-- về 0 và đặt default/NOT NULL để tránh tái diễn:
UPDATE booking_versions SET number_of_vehicles = 0 WHERE number_of_vehicles IS NULL;
ALTER TABLE booking_versions ALTER COLUMN number_of_vehicles SET DEFAULT 0;
ALTER TABLE booking_versions ALTER COLUMN number_of_vehicles SET NOT NULL;
