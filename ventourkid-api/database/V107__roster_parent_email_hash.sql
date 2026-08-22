ALTER TABLE booking_roster_students
    ADD COLUMN IF NOT EXISTS parent_email_hash varchar(128);

CREATE INDEX IF NOT EXISTS idx_brs_parent_email_hash
    ON booking_roster_students (parent_email_hash)
    WHERE parent_email_hash IS NOT NULL AND roster_status = 'ACTIVE';
