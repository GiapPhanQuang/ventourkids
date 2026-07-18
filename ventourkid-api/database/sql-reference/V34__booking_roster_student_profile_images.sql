ALTER TABLE booking_roster_students
    ADD COLUMN IF NOT EXISTS profile_image_url TEXT,
    ADD COLUMN IF NOT EXISTS profile_image_document_metadata_id UUID REFERENCES document_metadata(id),
    ADD COLUMN IF NOT EXISTS profile_image_uploaded_at TIMESTAMP WITH TIME ZONE;

CREATE INDEX IF NOT EXISTS idx_booking_roster_students_profile_image
    ON booking_roster_students (profile_image_uploaded_at DESC)
    WHERE profile_image_url IS NOT NULL;
