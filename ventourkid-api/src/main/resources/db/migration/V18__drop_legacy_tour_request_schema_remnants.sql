-- Reference-only (dự án dùng Hibernate ddl-auto:update, KHÔNG dùng Flyway để auto-apply).
-- Chạy thủ công 1 lần trên DB dev thật đang gặp lỗi INSERT/UPDATE bookings|contracts.
--
-- Bối cảnh: V13__tour_request_and_booking.sql tạo bảng bookings/contracts theo model
-- TourRequest+Booking đã bị ADR-02 bác bỏ. ddl-auto:update chỉ ADD cột/bảng còn thiếu
-- theo entity hiện tại, KHÔNG BAO GIỜ xoá cột/constraint cũ không còn được entity nào
-- tham chiếu — nên các cột/constraint dưới đây vẫn còn "sống" trong DB thật và chặn
-- luồng Booking/Contract mới (BKG_*), dù code Java không hề biết tới chúng.

-- ── bookings ────────────────────────────────────────────────────────────────
ALTER TABLE bookings DROP CONSTRAINT IF EXISTS fk_bookings_tour_request;
ALTER TABLE bookings DROP CONSTRAINT IF EXISTS ck_bookings_status;
ALTER TABLE bookings DROP COLUMN IF EXISTS tour_request_id;
-- Các cột khác của model cũ (confirmed_by_profile_id, proposed_package_id, estimated_price,
-- deposit_amount, proposal_valid_until, proposal_note, change_request_reason, confirmed_at)
-- đều nullable, không chặn insert — có thể drop sau khi rảnh, không cấp bách.

-- ── XUNG ĐỘT KHÁC NHÁNH: com.ventourkids.features.booking.entity.Booking ────
-- Nhánh remote `feature/student-roster-import` (commit 6e64138, CHƯA merge vào
-- feature/booking hay dev) độc lập tạo một class CÙNG TÊN
-- `com.ventourkids.features.booking.entity.Booking` @Table(name="bookings"),
-- nhưng đại diện một khái niệm hoàn toàn khác ("minimal booking aggregate used
-- by roster imports to attach students to a trip booking" — chỉ có
-- school_id/academic_year, không có status enum/tour_package_id/sales_staff...).
-- DB dev đang dùng đã từng được bootstrap bởi phiên bản đó (hoặc 1 merge có nó)
-- nên bảng bookings vật lý vẫn còn 2 cột NOT NULL của phiên bản kia:
ALTER TABLE bookings DROP COLUMN IF EXISTS school_id;
ALTER TABLE bookings DROP COLUMN IF EXISTS academic_year;
-- ⚠ ĐÂY LÀ FIX TẠM ĐỂ UNBLOCK TEST, KHÔNG PHẢI FIX THẬT. Khi nhánh
-- feature/student-roster-import merge vào dev, sẽ có xung đột file Java thật
-- sự trên Booking.java (không tự động merge được) — cần Tech Lead quyết định:
-- (a) BookingRosterStudent trỏ thẳng vào Booking thật (booking feature) thay vì
--     định nghĩa Booking riêng, hoặc (b) đổi tên bảng/entity phía roster
--     (vd RosterTripBooking/roster_trip_bookings) để tách hẳn 2 khái niệm.
-- Xem ADR-02 (Booking domain model) — chưa có ADR nào xử lý xung đột này.

-- ── contracts (entity Contract mới dùng CHUNG tên bảng "contracts") ─────────
ALTER TABLE contracts DROP CONSTRAINT IF EXISTS fk_contracts_booking;
ALTER TABLE contracts DROP CONSTRAINT IF EXISTS fk_contracts_uploaded_by;
ALTER TABLE contracts DROP CONSTRAINT IF EXISTS ck_contracts_status;
ALTER TABLE contracts DROP CONSTRAINT IF EXISTS ck_contracts_type;
ALTER TABLE contracts DROP COLUMN IF EXISTS booking_id;
ALTER TABLE contracts DROP COLUMN IF EXISTS uploaded_by_sales_profile_id;
ALTER TABLE contracts DROP COLUMN IF EXISTS contract_no;
ALTER TABLE contracts DROP COLUMN IF EXISTS contract_type;
-- signed_file_id/signed_file_name/signed_file_url/signed_at đều nullable, không chặn insert.

-- ── Bảng mồ côi hoàn toàn (không entity/code nào tham chiếu) — dọn tuỳ chọn ─
-- DROP TABLE IF EXISTS tour_request_items;
-- DROP TABLE IF EXISTS tour_requests;
-- DROP TABLE IF EXISTS trb_audit_events;
-- (Comment sẵn, không bắt buộc để unblock test — bật lên nếu muốn dọn hẳn.)
