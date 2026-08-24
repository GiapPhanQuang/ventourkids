-- Day-of headcount vs contracted money. Does not mutate contracts.confirmed_total_amount.
CREATE TABLE IF NOT EXISTS tour_settlements (
    id uuid PRIMARY KEY,
    operation_plan_id uuid NOT NULL UNIQUE REFERENCES operation_plans (id),
    booking_id uuid NOT NULL,
    contract_id uuid,
    contracted jsonb NOT NULL DEFAULT '{}'::jsonb,
    actual jsonb NOT NULL DEFAULT '{}'::jsonb,
    billed jsonb NOT NULL DEFAULT '{}'::jsonb,
    status varchar(24) NOT NULL DEFAULT 'DRAFT',
    outcome varchar(32) NOT NULL DEFAULT 'PENDING',
    note varchar(3000),
    confirmed_by uuid,
    confirmed_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_tour_settlements_booking
    ON tour_settlements (booking_id);
