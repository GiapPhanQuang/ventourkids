-- A roster parent verifies ownership with the phone OTP, so installing the app
-- or creating an account must not be required to submit the public consent form.
ALTER TABLE public.authorization_records
    ALTER COLUMN confirmed_by DROP NOT NULL;

COMMENT ON COLUMN public.authorization_records.confirmed_by IS
    'Account that confirmed the decision when available; NULL for a roster parent verified by public-link SMS OTP.';
