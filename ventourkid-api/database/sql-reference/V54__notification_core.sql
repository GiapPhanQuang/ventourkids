-- In-app notification center (ADR-01 §5.7) — Basic + WebSocket (EDS v2.0).
-- Safe to re-run (IF NOT EXISTS).

CREATE TABLE IF NOT EXISTS notifications (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    type varchar(40) NOT NULL,
    priority varchar(20) NOT NULL,
    category varchar(20) NOT NULL,
    title varchar(200) NOT NULL,
    body text NOT NULL,
    reference_id uuid,
    reference_type varchar(40),
    payload jsonb NOT NULL DEFAULT '{}'::jsonb,
    source_event varchar(80),
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS notification_recipients (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    notification_id uuid NOT NULL REFERENCES notifications(id) ON DELETE CASCADE,
    account_id uuid NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
    delivery_status varchar(20) NOT NULL DEFAULT 'DELIVERED',
    read_at timestamptz,
    delivered_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT uk_notification_recipient UNIQUE (notification_id, account_id)
);

CREATE INDEX IF NOT EXISTS idx_notification_recipients_account_unread
    ON notification_recipients (account_id, read_at)
    WHERE read_at IS NULL;

CREATE INDEX IF NOT EXISTS idx_notifications_created_at
    ON notifications (created_at DESC);
