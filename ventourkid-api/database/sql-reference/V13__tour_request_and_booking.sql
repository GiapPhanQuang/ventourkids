-- Tour Request & Booking workflow (KTBMS-TRB-IMP-001).
-- destination_id / activity_id / package_id / file references are stored as
-- plain UUID columns without FK constraints because the owning tables
-- (destinations, activities, tour_packages, file_resources) do not exist yet
-- in this schema. They will be backfilled with proper FKs once those
-- upstream modules ship their own migrations (see KTBMS-TRB-IMP-001 Logic
-- Issues / ADR-002).

CREATE TABLE tour_requests (
    id                            UUID PRIMARY KEY,
    requested_by_profile_id       UUID NOT NULL,
    created_by_sales_profile_id   UUID,
    reviewed_by_sales_profile_id  UUID,
    package_id                    UUID,
    request_type                  VARCHAR(40) NOT NULL DEFAULT 'SCHOOL_INITIATED',
    expected_student_count        INT NOT NULL CHECK (expected_student_count > 0),
    desired_date                  DATE NOT NULL,
    status                        VARCHAR(40) NOT NULL DEFAULT 'PENDING',
    notes                         VARCHAR(2000),
    rejection_reason              VARCHAR(500),
    reviewed_at                   TIMESTAMP WITH TIME ZONE,
    created_at                    TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at                    TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_tour_requests_requested_by
        FOREIGN KEY (requested_by_profile_id) REFERENCES school_representative_profiles(id),
    CONSTRAINT fk_tour_requests_created_by_sales
        FOREIGN KEY (created_by_sales_profile_id) REFERENCES sales_staff_profiles(id),
    CONSTRAINT fk_tour_requests_reviewed_by_sales
        FOREIGN KEY (reviewed_by_sales_profile_id) REFERENCES sales_staff_profiles(id),
    CONSTRAINT ck_tour_requests_request_type
        CHECK (request_type IN ('SCHOOL_INITIATED', 'SALES_DRAFT')),
    CONSTRAINT ck_tour_requests_status
        CHECK (status IN ('PENDING', 'ACCEPTED', 'REJECTED', 'CANCELLED'))
);
CREATE INDEX idx_tour_requests_status ON tour_requests(status);
CREATE INDEX idx_tour_requests_requested_by ON tour_requests(requested_by_profile_id);

CREATE TABLE tour_request_items (
    id               UUID PRIMARY KEY,
    tour_request_id  UUID NOT NULL,
    destination_id   UUID NOT NULL,
    activity_id      UUID,
    created_at       TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at       TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_tour_request_items_request
        FOREIGN KEY (tour_request_id) REFERENCES tour_requests(id) ON DELETE CASCADE
);
CREATE INDEX idx_tour_request_items_request ON tour_request_items(tour_request_id);

CREATE TABLE bookings (
    id                       UUID PRIMARY KEY,
    tour_request_id          UUID NOT NULL UNIQUE,
    confirmed_by_profile_id   UUID,
    proposed_package_id       UUID,
    estimated_price            NUMERIC(14,2),
    deposit_amount             NUMERIC(14,2),
    proposal_valid_until       DATE,
    proposal_note              VARCHAR(2000),
    change_request_reason      VARCHAR(2000),
    status                     VARCHAR(40) NOT NULL DEFAULT 'DRAFT',
    confirmed_at                TIMESTAMP WITH TIME ZONE,
    created_at                  TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at                  TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_bookings_tour_request
        FOREIGN KEY (tour_request_id) REFERENCES tour_requests(id),
    CONSTRAINT fk_bookings_confirmed_by
        FOREIGN KEY (confirmed_by_profile_id) REFERENCES school_representative_profiles(id),
    CONSTRAINT ck_bookings_status
        CHECK (status IN ('DRAFT', 'PROPOSAL', 'CHANGES_REQUESTED', 'CONFIRMED', 'CANCELLED'))
);
CREATE INDEX idx_bookings_status ON bookings(status);

CREATE TABLE contracts (
    id                            UUID PRIMARY KEY,
    booking_id                    UUID NOT NULL,
    uploaded_by_sales_profile_id  UUID NOT NULL,
    contract_no                   VARCHAR(40) NOT NULL UNIQUE,
    contract_type                 VARCHAR(40) NOT NULL DEFAULT 'SERVICE_AGREEMENT',
    status                        VARCHAR(40) NOT NULL DEFAULT 'DRAFT',
    signed_file_id                UUID,
    signed_file_name              VARCHAR(255),
    signed_file_url               VARCHAR(1000),
    signed_at                     TIMESTAMP WITH TIME ZONE,
    created_at                    TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at                    TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_contracts_booking
        FOREIGN KEY (booking_id) REFERENCES bookings(id),
    CONSTRAINT fk_contracts_uploaded_by
        FOREIGN KEY (uploaded_by_sales_profile_id) REFERENCES sales_staff_profiles(id),
    CONSTRAINT ck_contracts_type
        CHECK (contract_type IN ('SERVICE_AGREEMENT', 'ADDENDUM')),
    CONSTRAINT ck_contracts_status
        CHECK (status IN ('DRAFT', 'IN_REVIEW', 'PENDING_SIGNATURE', 'SIGNED', 'CANCELLED'))
);
CREATE UNIQUE INDEX idx_contracts_booking_active
    ON contracts(booking_id)
    WHERE status <> 'CANCELLED';

CREATE TABLE trb_audit_events (
    id                 UUID PRIMARY KEY,
    actor_account_id   UUID NOT NULL,
    target_entity_type VARCHAR(40) NOT NULL,
    target_entity_id   UUID NOT NULL,
    action             VARCHAR(80) NOT NULL,
    reason             VARCHAR(2000),
    created_at         TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX idx_trb_audit_events_target ON trb_audit_events(target_entity_type, target_entity_id);
