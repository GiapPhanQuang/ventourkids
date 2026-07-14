-- V38 — School address lives only on schools.address_line; destinations are tour-package destinations only.
-- Run after deploying code that stores booking pickup/dropoff as itinerary slots (kind PICKUP/DROPOFF)
-- instead of creating per-school destination/activity anchors.

-- Tour package itinerary also uses generic school slots. This repeats V36 intentionally so running V38
-- alone fixes databases restored from older backups where tour_package_itinerary_item.kind is missing.
ALTER TABLE tour_package_itinerary_item
    ADD COLUMN IF NOT EXISTS kind VARCHAR(20) NOT NULL DEFAULT 'NORMAL';

ALTER TABLE tour_package_itinerary_item
    ALTER COLUMN activity_id DROP NOT NULL;

ALTER TABLE tour_package_itinerary_item
    DROP CONSTRAINT IF EXISTS ck_tour_package_itinerary_item_kind;

ALTER TABLE tour_package_itinerary_item
    ADD CONSTRAINT ck_tour_package_itinerary_item_kind
        CHECK (kind IN ('NORMAL', 'PICKUP', 'DROPOFF'));

ALTER TABLE tour_package_itinerary_item
    DROP CONSTRAINT IF EXISTS ck_tour_package_itinerary_item_activity_by_kind;

ALTER TABLE tour_package_itinerary_item
    ADD CONSTRAINT ck_tour_package_itinerary_item_activity_by_kind
        CHECK ((kind = 'NORMAL' AND activity_id IS NOT NULL)
            OR (kind IN ('PICKUP', 'DROPOFF') AND activity_id IS NULL));

-- Booking proposal itinerary now mirrors tour_package_itinerary_item:
-- NORMAL rows point to catalog activity_templates; PICKUP/DROPOFF rows are school slots and have no activity_id.
ALTER TABLE booking_itinerary_items
    ADD COLUMN IF NOT EXISTS kind VARCHAR(20) NOT NULL DEFAULT 'NORMAL';

ALTER TABLE booking_itinerary_items
    ALTER COLUMN activity_id DROP NOT NULL;

UPDATE booking_itinerary_items bii
SET kind = at.kind,
    activity_id = NULL
FROM activity_templates at
WHERE bii.activity_id = at.id
  AND at.kind IN ('PICKUP', 'DROPOFF');

ALTER TABLE booking_itinerary_items
    DROP CONSTRAINT IF EXISTS ck_booking_itinerary_items_kind;

ALTER TABLE booking_itinerary_items
    ADD CONSTRAINT ck_booking_itinerary_items_kind
        CHECK (kind IN ('NORMAL', 'PICKUP', 'DROPOFF'));

ALTER TABLE booking_itinerary_items
    DROP CONSTRAINT IF EXISTS ck_booking_itinerary_items_activity_by_kind;

ALTER TABLE booking_itinerary_items
    ADD CONSTRAINT ck_booking_itinerary_items_activity_by_kind
        CHECK ((kind = 'NORMAL' AND activity_id IS NOT NULL)
            OR (kind IN ('PICKUP', 'DROPOFF') AND activity_id IS NULL));

-- Remove old school anchor activities/destinations from the catalog context.
DELETE FROM activity_templates
WHERE kind IN ('PICKUP', 'DROPOFF');

DELETE FROM destinations
WHERE school_id IS NOT NULL;

DROP INDEX IF EXISTS idx_destinations_school_id;
ALTER TABLE destinations DROP COLUMN IF EXISTS school_id;
