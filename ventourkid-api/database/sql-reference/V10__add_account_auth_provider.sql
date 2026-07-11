ALTER TABLE accounts
    ADD COLUMN auth_provider VARCHAR(32) NOT NULL DEFAULT 'LOCAL';

ALTER TABLE accounts
    ADD CONSTRAINT ck_accounts_auth_provider
    CHECK (auth_provider IN ('LOCAL', 'GOOGLE', 'FACEBOOK'));
