-- ============================================================
-- V17__booking_and_versions.sql
-- SCHEMA REFERENCE ONLY — dự án dùng Hibernate ddl-auto:update,
-- File tham chiếu, không được tự động áp dụng bởi
-- bất kỳ tool nào; nó chỉ ghi lại schema mà entity JPA sẽ tạo ra,
-- để tiện review/đối chiếu (theo cùng quy ước V1-V16 hiện có
-- trong thư mục này).
--
-- Module: Booking (Sales, Booking & Contract Management — MF02)
-- Thay thế: V13__tour_request_and_booking.sql, V14__seed_trb_role_permissions.sql
--           (mô tả mô hình TourRequest cũ đã bị bác bỏ — xem ADR-02/03/04)
-- Tác liệu: KTBMS-BOOKING-EDS-001_Backend.md, ADR-02.md, ADR-03.md, ADR-04.md
-- ============================================================

-- Booking Request — entity trung tâm duy nhất (ADR-02). Không có bảng tour_requests riêng.
-- FK tới school_representative_profiles/sales_staff_profiles/tour_packages CỐ Ý bỏ qua
-- (lưu UUID thô) để giữ tách biệt bounded context Sales & Booking khỏi Identity &
-- Access / Tour Package Management — xem ADR-02 §4.
CREATE TABLE bookings (
    id                                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    school_representative_profile_id UUID        NOT NULL,          -- không FK, xem ghi chú trên
    tour_package_id                  UUID,                          -- nullable, không FK — Tour Package Management module chưa tồn tại
    sales_staff_profile_id           UUID,                          -- null cho tới khi Sales claim
    status                            VARCHAR(40) NOT NULL DEFAULT 'DRAFT'
        CONSTRAINT ck_bookings_status CHECK (status IN (
            'DRAFT', 'PENDING', 'IN_CONSULTATION', 'PROPOSAL_SENT', 'ACCEPTED',
            'CONTRACT_UPLOADED', 'CONTRACT_APPROVED', 'CONFIRMED', 'CANCELLED', 'COMPLETED'
        )),                                                          -- BR-117 8+2 trạng thái, ADR-03
    expected_student_count           INTEGER     NOT NULL,
    target_grade                     VARCHAR(40),
    desired_tour_date                DATE        NOT NULL,
    special_requirements             VARCHAR(2000),
    version                          BIGINT      NOT NULL DEFAULT 0, -- optimistic lock, BR-10
    created_at                       TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at                       TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX idx_bookings_school_rep ON bookings(school_representative_profile_id);
CREATE INDEX idx_bookings_sales_staff ON bookings(sales_staff_profile_id);
CREATE INDEX idx_bookings_status ON bookings(status);

-- Proposal/báo giá có version, gắn với một Booking (ADR-02). ACCEPTED thì bất biến (BR-112).
CREATE TABLE booking_versions (
    id                        UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id                UUID        NOT NULL REFERENCES bookings(id) ON DELETE CASCADE,
    version_no                INTEGER     NOT NULL,
    representative_full_name  VARCHAR(200),
    representative_gender     VARCHAR(20),
    position_title            VARCHAR(100),
    number_of_students        INTEGER     NOT NULL,
    number_of_tour_guides     INTEGER     NOT NULL DEFAULT 0,
    number_of_trackers        INTEGER     NOT NULL DEFAULT 0,
    price_per_student         NUMERIC(14,2) NOT NULL,
    deposit_amount            NUMERIC(14,2) NOT NULL,
    payment_due_date          DATE        NOT NULL,
    proposal_valid_until      DATE        NOT NULL,
    payment_terms             VARCHAR(2000),
    status                    VARCHAR(40) NOT NULL DEFAULT 'SENT'
        CONSTRAINT ck_booking_versions_status CHECK (status IN ('SENT', 'ACCEPTED', 'VOID')), -- BR-10/110/112
    created_at                TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at                TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX idx_booking_versions_booking_id ON booking_versions(booking_id, version_no DESC);
-- BR-10: tối đa 1 version SENT (active) tại một thời điểm per booking.
CREATE UNIQUE INDEX idx_booking_versions_one_active_sent
    ON booking_versions(booking_id) WHERE status = 'SENT';

-- Điểm dừng trong hành trình, gắn với một BookingVersion cụ thể (nội dung proposal).
CREATE TABLE booking_itinerary_items (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_version_id UUID        NOT NULL REFERENCES booking_versions(id) ON DELETE CASCADE,
    start_datetime     TIMESTAMP WITH TIME ZONE NOT NULL,
    kind               VARCHAR(20) NOT NULL DEFAULT 'NORMAL'
        CONSTRAINT ck_booking_itinerary_items_kind CHECK (kind IN ('NORMAL', 'PICKUP', 'DROPOFF')),
    activity_id        UUID,  -- NORMAL trỏ activity catalog; PICKUP/DROPOFF là slot trường, không activity
    created_at         TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at         TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    CONSTRAINT ck_booking_itinerary_items_activity_by_kind CHECK (
        (kind = 'NORMAL' AND activity_id IS NOT NULL)
        OR (kind IN ('PICKUP', 'DROPOFF') AND activity_id IS NULL)
    )
);

CREATE INDEX idx_booking_itinerary_items_version_id ON booking_itinerary_items(booking_version_id);

-- Hạng mục phụ thu, gắn với một BookingVersion.
-- ⚠ Cột chính xác cần đối chiếu lại erd_v0.drawio.html box "booking_additional_items"
-- trước khi coi là final — xem EDS-001 §5.2 độ tin cậy Trung bình.
CREATE TABLE booking_additional_items (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_version_id UUID        NOT NULL REFERENCES booking_versions(id) ON DELETE CASCADE,
    name               VARCHAR(200) NOT NULL,
    quantity           INTEGER      NOT NULL DEFAULT 1,
    unit_price         NUMERIC(14,2) NOT NULL,
    created_at         TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at         TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX idx_booking_additional_items_version_id ON booking_additional_items(booking_version_id);

-- Mẫu hợp đồng tái sử dụng (ADR-04 §6 Risks — chưa có UI chọn template trong ui_prototype).
CREATE TABLE contract_templates (
    id      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name    VARCHAR(200) NOT NULL,
    content TEXT         NOT NULL
);

-- Hợp đồng gắn với BookingVersion (không phải Booking) — ADR-04. Contract.status độc lập
-- Booking.status. signed_document_id trỏ tới document_metadata (identity feature) —
-- KHÔNG lưu URL trực tiếp vì presigned URL hết hạn sau 15 phút.
CREATE TABLE contracts (
    id                                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_version_id                 UUID        NOT NULL REFERENCES booking_versions(id) ON DELETE CASCADE,
    contract_template_id               UUID REFERENCES contract_templates(id),
    content                            TEXT,
    signed_document_id                 UUID,        -- FK tới document_metadata(id), không ràng buộc cứng ở đây
    status                             VARCHAR(40) NOT NULL DEFAULT 'DRAFT'
        CONSTRAINT ck_contracts_status CHECK (status IN ('DRAFT', 'SUBMITTED', 'APPROVED', 'REJECTED')), -- ADR-04
    rejection_reason                   VARCHAR(2000),
    submitted_at                       TIMESTAMP WITH TIME ZONE,
    reviewed_by_tour_manager_profile_id UUID,       -- không FK, xem ghi chú bounded context ở trên
    reviewed_at                        TIMESTAMP WITH TIME ZONE,
    created_at                         TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at                         TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX idx_contracts_booking_version_id ON contracts(booking_version_id);
-- ADR-04 §4: tối đa 1 contract "active" (DRAFT/SUBMITTED/APPROVED) per booking_version.
CREATE UNIQUE INDEX idx_contracts_one_active_per_version
    ON contracts(booking_version_id) WHERE status IN ('DRAFT', 'SUBMITTED', 'APPROVED');

-- BR-118 — lịch sử đầy đủ mọi transition của Booking.status, append-only.
CREATE TABLE booking_status_history (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id        UUID        NOT NULL REFERENCES bookings(id) ON DELETE CASCADE,
    from_status       VARCHAR(40),
    to_status         VARCHAR(40) NOT NULL,
    actor_account_id  UUID        NOT NULL REFERENCES accounts(id),
    reason            VARCHAR(2000),
    occurred_at       TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX idx_booking_status_history_booking_id ON booking_status_history(booking_id, occurred_at ASC);

-- Preliminary — UC-PAY-01~04 (Invoice/Payment). Không có màn hình prototype nào xác nhận
-- luồng này; giữ ở mức tối giản theo ERD (contract_id, amount, type). Xem EDS-001 §5.2.
CREATE TABLE transactions (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    contract_id UUID        NOT NULL REFERENCES contracts(id),
    amount      NUMERIC(14,2) NOT NULL,
    type        VARCHAR(40) NOT NULL
        CONSTRAINT ck_transactions_type CHECK (type IN ('DEPOSIT', 'BALANCE', 'REFUND')),
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX idx_transactions_contract_id ON transactions(contract_id);
