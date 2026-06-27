CREATE TABLE IF NOT EXISTS tour_requests (
    id UUID PRIMARY KEY,
    requested_by_profile_id UUID NOT NULL,
    created_by_sales_profile_id UUID,
    package_id UUID,
    request_type VARCHAR(32),
    expected_student_count INTEGER,
    desired_date DATE,
    status VARCHAR(32),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

ALTER TABLE bookings
ADD COLUMN IF NOT EXISTS school_id UUID REFERENCES schools (id),
DROP COLUMN IF EXISTS academic_year;

ADD COLUMN IF NOT EXISTS tour_request_id UUID REFERENCES tour_requests (id),
ADD COLUMN IF NOT EXISTS confirmed_by_profile_id UUID,
ADD COLUMN IF NOT EXISTS status VARCHAR(32),
ADD COLUMN IF NOT EXISTS confirmed_at TIMESTAMP WITH TIME ZONE,
DROP COLUMN IF EXISTS proposed_package_id,
DROP COLUMN IF EXISTS estimated_price,
DROP COLUMN IF EXISTS deposit_amount,
DROP COLUMN IF EXISTS proposal_valid_until,
DROP COLUMN IF EXISTS proposal_note,
DROP COLUMN IF EXISTS change_request_reason;