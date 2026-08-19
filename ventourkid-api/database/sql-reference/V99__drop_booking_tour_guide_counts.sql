BEGIN;

ALTER TABLE IF EXISTS public.booking_versions
    DROP COLUMN IF EXISTS number_of_tour_guides;

ALTER TABLE IF EXISTS public.bookings
    DROP COLUMN IF EXISTS expected_tour_guide_count;

COMMIT;
