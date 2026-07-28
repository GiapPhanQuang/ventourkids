-- Gói tour là mẫu tái sử dụng: lịch trình chỉ mang thời điểm tương đối trong ngày
-- (và số ngày trong gói), không gắn ngày lịch tuyệt đối.
-- start_time (timestamptz) → day_no (int) + time_of_day (time).

ALTER TABLE public.tour_package_itinerary_item
    ADD COLUMN IF NOT EXISTS day_no integer,
    ADD COLUMN IF NOT EXISTS time_of_day time without time zone;

-- Backfill giờ theo Asia/Ho_Chi_Minh; day_no = chênh lệch ngày so với mốc sớm nhất của package.
WITH package_anchor AS (
    SELECT
        tour_package_id,
        MIN((start_time AT TIME ZONE 'Asia/Ho_Chi_Minh')::date) AS first_day
    FROM public.tour_package_itinerary_item
    WHERE start_time IS NOT NULL
    GROUP BY tour_package_id
)
UPDATE public.tour_package_itinerary_item AS item
SET
    time_of_day = COALESCE(
        item.time_of_day,
        (item.start_time AT TIME ZONE 'Asia/Ho_Chi_Minh')::time
    ),
    day_no = COALESCE(
        item.day_no,
        GREATEST(
            1,
            ((item.start_time AT TIME ZONE 'Asia/Ho_Chi_Minh')::date - package_anchor.first_day) + 1
        )
    )
FROM package_anchor
WHERE item.tour_package_id = package_anchor.tour_package_id
  AND item.start_time IS NOT NULL;

UPDATE public.tour_package_itinerary_item
SET
    time_of_day = COALESCE(time_of_day, TIME '08:00'),
    day_no = COALESCE(day_no, 1)
WHERE time_of_day IS NULL OR day_no IS NULL;

ALTER TABLE public.tour_package_itinerary_item
    ALTER COLUMN day_no SET DEFAULT 1,
    ALTER COLUMN day_no SET NOT NULL,
    ALTER COLUMN time_of_day SET NOT NULL;

ALTER TABLE public.tour_package_itinerary_item
    DROP CONSTRAINT IF EXISTS ck_tour_package_itinerary_item_day_no;

ALTER TABLE public.tour_package_itinerary_item
    ADD CONSTRAINT ck_tour_package_itinerary_item_day_no CHECK (day_no >= 1);

ALTER TABLE public.tour_package_itinerary_item
    DROP COLUMN IF EXISTS start_time;

DROP INDEX IF EXISTS public.idx_tour_package_itinerary_item_package_sort;

CREATE INDEX idx_tour_package_itinerary_item_package_sort
    ON public.tour_package_itinerary_item (tour_package_id, sort_order, day_no, time_of_day);

COMMENT ON COLUMN public.tour_package_itinerary_item.day_no IS
    'Ngày thứ N trong gói (1-based). Kết hợp desired_tour_date khi materialize booking.';
COMMENT ON COLUMN public.tour_package_itinerary_item.time_of_day IS
    'Giờ trong ngày (không kèm ngày lịch). Timezone VN khi materialize.';
