ALTER TABLE booking_roster_students
    ADD COLUMN IF NOT EXISTS parent_email_encrypted varchar(512);
