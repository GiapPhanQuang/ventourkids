package com.ventourkids.management.tourcatalog;

import com.ventourkids.management.tourcatalog.entity.TourPackageItineraryItem;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;

class PackageItineraryScheduleTimeTest {

    @Test
    void roundTrip_preservesTimeOfDayInVietnamZone() {
        TourPackageItineraryItem item = new TourPackageItineraryItem();
        Instant input = Instant.parse("2026-09-15T01:30:00Z"); // 08:30 ICT

        PackageItineraryScheduleTime.applyFromInstant(item, input);

        assertThat(item.getDayNo()).isEqualTo(1);
        assertThat(item.getTimeOfDay()).isEqualTo(LocalTime.of(8, 30));

        TourPackageItineraryItem roundTripped = new TourPackageItineraryItem();
        PackageItineraryScheduleTime.applyFromInstant(roundTripped, PackageItineraryScheduleTime.toInstant(item));
        assertThat(roundTripped.getTimeOfDay()).isEqualTo(LocalTime.of(8, 30));
    }
}
