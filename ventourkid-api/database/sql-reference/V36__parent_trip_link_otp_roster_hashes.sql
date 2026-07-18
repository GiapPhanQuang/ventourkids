-- Parent trip link OTP flow: roster lookup and optional stronger verification hashes.

ALTER TABLE booking_roster_students
    ADD COLUMN IF NOT EXISTS parent_phone_hash VARCHAR(128);

ALTER TABLE booking_roster_students
    ADD COLUMN IF NOT EXISTS identity_number_hash VARCHAR(128);

ALTER TABLE booking_roster_students
    ADD COLUMN IF NOT EXISTS fallback_key_hash VARCHAR(128);

CREATE INDEX IF NOT EXISTS idx_booking_roster_students_parent_phone_hash_active
    ON booking_roster_students(parent_phone_hash)
    WHERE parent_phone_hash IS NOT NULL
      AND roster_status = 'ACTIVE'
      AND anonymized_at IS NULL;

CREATE INDEX IF NOT EXISTS idx_booking_roster_students_identity_number_hash
    ON booking_roster_students(identity_number_hash)
    WHERE identity_number_hash IS NOT NULL
      AND roster_status = 'ACTIVE'
      AND anonymized_at IS NULL;

CREATE INDEX IF NOT EXISTS idx_booking_roster_students_fallback_key_hash
    ON booking_roster_students(fallback_key_hash)
    WHERE fallback_key_hash IS NOT NULL
      AND roster_status = 'ACTIVE'
      AND anonymized_at IS NULL;

CREATE INDEX IF NOT EXISTS idx_parent_trip_links_active_valid
    ON parent_trip_links(parent_profile_id, roster_student_id, operation_plan_id, expires_at)
    WHERE status = 'ACTIVE';
