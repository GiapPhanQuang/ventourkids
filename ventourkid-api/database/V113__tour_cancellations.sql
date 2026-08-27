-- Late tour cancellation (ACCEPTED / CONFIRMED) — policy quote + execution audit.
-- Does not mutate contracts.confirmed_*; contract status may move SIGNED → TERMINATED.

CREATE TABLE IF NOT EXISTS tour_cancellations (
    id uuid PRIMARY KEY,
    booking_id uuid NOT NULL REFERENCES bookings (id),
    operation_plan_id uuid REFERENCES operation_plans (id),
    contract_id uuid REFERENCES contracts (id),
    status varchar(24) NOT NULL DEFAULT 'REQUESTED',
    grounds varchar(32) NOT NULL DEFAULT 'SCHOOL',
    days_until_tour integer,
    policy_band varchar(16),
    policy_snapshot jsonb NOT NULL DEFAULT '{}'::jsonb,
    deposit_amount numeric(14, 2),
    amount_paid numeric(14, 2),
    fixed_fee numeric(14, 2) NOT NULL DEFAULT 0,
    non_refundable_cost numeric(14, 2) NOT NULL DEFAULT 0,
    suggested_refund numeric(14, 2),
    actual_refund numeric(14, 2),
    reason varchar(3000),
    requested_by varchar(255),
    request_channel varchar(40),
    requested_by_account_id uuid,
    executed_by_account_id uuid,
    rejected_by_account_id uuid,
    rejection_reason varchar(2000),
    executed_at timestamptz,
    rejected_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_tour_cancellations_booking_open_request
    ON tour_cancellations (booking_id)
    WHERE status = 'REQUESTED';

CREATE UNIQUE INDEX IF NOT EXISTS uq_tour_cancellations_booking_executed
    ON tour_cancellations (booking_id)
    WHERE status = 'EXECUTED';

CREATE INDEX IF NOT EXISTS idx_tour_cancellations_booking
    ON tour_cancellations (booking_id);

CREATE INDEX IF NOT EXISTS idx_tour_cancellations_status
    ON tour_cancellations (status);

ALTER TABLE public.contracts
    ADD COLUMN IF NOT EXISTS cancellation_policy_snapshot jsonb;

INSERT INTO public.system_policies (
    id, code, name, category, value_text, value_jsonb, description, created_at, updated_at
) VALUES (
    gen_random_uuid(),
    'TOUR_CANCELLATION',
    'Tour cancellation refund bands',
    'BOOKING',
    'gte14',
    '{
      "bands": {
        "gte14": { "minDays": 14, "keepDepositPercent": 0, "description": "Hoàn 100% đã thu trừ phí cố định" },
        "d7_13": { "minDays": 7, "maxDays": 13, "keepDepositPercent": 50, "description": "Giữ 50% cọc" },
        "d3_6": { "minDays": 3, "maxDays": 6, "keepDepositPercent": 100, "description": "Giữ 100% cọc" },
        "lt3": { "maxDays": 2, "keepDepositPercent": 100, "noRefund": true, "description": "Không hoàn" }
      },
      "operatorFaultFullRefund": true,
      "forceMajeureFullRefund": true
    }'::jsonb,
    'Suggested refund when cancelling ACCEPTED/CONFIRMED tours (school / operator fault / force majeure).',
    now(),
    now()
)
ON CONFLICT (code) DO NOTHING;
