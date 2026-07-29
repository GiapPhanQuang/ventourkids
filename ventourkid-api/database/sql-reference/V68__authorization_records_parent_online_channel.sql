-- Allow parent mobile app to record face-attendance authorization consent.
-- Required after feat: parent face attendance authorization (PARENT_ONLINE channel).

ALTER TABLE public.authorization_records
    DROP CONSTRAINT IF EXISTS authorization_records_channel_chk;

ALTER TABLE public.authorization_records
    ADD CONSTRAINT authorization_records_channel_chk CHECK (
        confirmation_channel IN ('SCHOOL_ONLINE', 'PHONE_PROXY', 'PARENT_ONLINE')
    );

COMMENT ON COLUMN public.authorization_records.confirmation_channel IS
    'SCHOOL_ONLINE (School Rep web) | PHONE_PROXY (Ops/Sale for OFFLINE schools) | PARENT_ONLINE (parent mobile app)';
