ALTER TABLE accounts ADD COLUMN email VARCHAR(254);

CREATE UNIQUE INDEX idx_accounts_email_lower
    ON accounts (LOWER(email))
    WHERE email IS NOT NULL;
