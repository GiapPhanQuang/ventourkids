ALTER TABLE accounts DROP CONSTRAINT IF EXISTS ck_accounts_status;

ALTER TABLE accounts ADD CONSTRAINT ck_accounts_status CHECK (
    status IN (
        'ACTIVE',
        'LOCKED',
        'SUSPENDED',
        'DEACTIVATED',
        'ANONYMIZED',
        'PENDING_SCHOOL_REVIEW',
        'PHONE_VERIFICATION_PENDING',
        'ADMIN_APPROVAL_PENDING',
        'REVISION_REQUIRED',
        'FINAL_REJECTED'
    )
);
