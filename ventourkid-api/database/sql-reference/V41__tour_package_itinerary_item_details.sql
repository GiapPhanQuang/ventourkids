-- V41 — package itinerary items are concrete steps under reusable activity templates.
ALTER TABLE tour_package_itinerary_item
    ADD COLUMN IF NOT EXISTS title VARCHAR(200),
    ADD COLUMN IF NOT EXISTS description TEXT,
    ADD COLUMN IF NOT EXISTS sort_order INTEGER NOT NULL DEFAULT 0;

CREATE INDEX IF NOT EXISTS idx_tour_package_itinerary_item_package_sort
    ON tour_package_itinerary_item (tour_package_id, sort_order, start_time);
