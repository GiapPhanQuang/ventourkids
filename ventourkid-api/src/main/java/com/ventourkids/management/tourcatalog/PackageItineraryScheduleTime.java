package com.ventourkids.management.tourcatalog;

import com.ventourkids.management.tourcatalog.entity.TourPackageItineraryItem;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/**
 * Converts between persisted relative schedule ({@code day_no}, {@code time_of_day})
 * and the legacy API {@link Instant} shape until clients adopt explicit day/time fields.
 */
public final class PackageItineraryScheduleTime {

    static final ZoneId TOUR_SCHEDULE_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final LocalDate REFERENCE_DATE = LocalDate.of(1970, 1, 1);

    private PackageItineraryScheduleTime() {
    }

    public static void applyFromInstant(TourPackageItineraryItem item, Instant startTime) {
        ZonedDateTime zoned = startTime.atZone(TOUR_SCHEDULE_ZONE);
        item.setDayNo(1);
        item.setTimeOfDay(zoned.toLocalTime());
    }

    public static Instant toInstant(TourPackageItineraryItem item) {
        return toInstant(item.getDayNo(), item.getTimeOfDay());
    }

    public static Instant toInstant(int dayNo, LocalTime timeOfDay) {
        int safeDayNo = Math.max(dayNo, 1);
        return REFERENCE_DATE.plusDays(safeDayNo - 1L)
                .atTime(timeOfDay)
                .atZone(TOUR_SCHEDULE_ZONE)
                .toInstant();
    }
}
