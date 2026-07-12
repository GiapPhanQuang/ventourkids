ALTER TABLE accounts ADD COLUMN username VARCHAR(50);

CREATE UNIQUE INDEX idx_accounts_username ON accounts(username);
