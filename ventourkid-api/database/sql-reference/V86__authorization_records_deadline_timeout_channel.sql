-- Allow system default FACE decline when public consent deadline passes without a parent response.
ALTER TABLE public.authorization_records
    DROP CONSTRAINT IF EXISTS authorization_records_channel_chk;

ALTER TABLE public.authorization_records
    ADD CONSTRAINT authorization_records_channel_chk CHECK (
        confirmation_channel IN (
            'SCHOOL_ONLINE',
            'PHONE_PROXY',
            'PARENT_ONLINE',
            'DEADLINE_TIMEOUT'
        )
    );

COMMENT ON COLUMN public.authorization_records.confirmation_channel IS
    'SCHOOL_ONLINE | PHONE_PROXY | PARENT_ONLINE | DEADLINE_TIMEOUT (auto FACE decline after consent package deadline)';
