-- Add participation_reason to school_representative_profiles
ALTER TABLE school_representative_profiles
ADD COLUMN IF NOT EXISTS participation_reason VARCHAR(1000);
