-- Allow GVCN rows imported as HOMEROOM_TEACHER.
BEGIN;

ALTER TABLE booking_roster_accompanying
    DROP CONSTRAINT IF EXISTS chk_accompanying_role;

ALTER TABLE booking_roster_accompanying
    ADD CONSTRAINT chk_accompanying_role
    CHECK (participant_role IN (
        'TEACHER',
        'HOMEROOM_TEACHER',
        'ACCOMPANYING_PARENT',
        'TOUR_GUIDE',
        'MEDICAL_STAFF'
    ));

COMMIT;
