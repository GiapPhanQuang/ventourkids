-- Accompanying adult contact email (optional). Written straight on import — no join to student parent_email.
ALTER TABLE booking_roster_accompanying
    ADD COLUMN IF NOT EXISTS email_encrypted varchar(512);
