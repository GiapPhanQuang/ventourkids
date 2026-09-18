package com.ventourkids.management.tourcatalog;

import com.ventourkids.management.activity.entity.ActivityKind;
import com.ventourkids.management.tourcatalog.entity.TourPackageItineraryItem;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TourPackageItinerarySortTest {

    @Test
    void sort_shouldOrderNormalStopsByTimeRegardlessOfSortOrder() {
        TourPackageItineraryItem afternoon = stop(ActivityKind.NORMAL, 1, LocalTime.of(14, 0), 0);
        TourPackageItineraryItem morning = stop(ActivityKind.NORMAL, 1, LocalTime.of(8, 0), 5);

        List<TourPackageItineraryItem> sorted = TourPackageItinerarySort.sort(List.of(afternoon, morning));

        assertThat(sorted).containsExactly(morning, afternoon);
    }

    @Test
    void sort_shouldKeepPickupFirstAndDropoffLast() {
        TourPackageItineraryItem dropoff = stop(ActivityKind.DROPOFF, 1, LocalTime.of(17, 0), 0);
        TourPackageItineraryItem pickup = stop(ActivityKind.PICKUP, 1, LocalTime.of(7, 0), 2);
        TourPackageItineraryItem morning = stop(ActivityKind.NORMAL, 1, LocalTime.of(9, 30), 1);

        List<TourPackageItineraryItem> sorted = TourPackageItinerarySort.sort(List.of(dropoff, pickup, morning));

        assertThat(sorted).containsExactly(pickup, morning, dropoff);
    }

    private static TourPackageItineraryItem stop(
            ActivityKind kind,
            int dayNo,
            LocalTime timeOfDay,
            int sortOrder) {
        TourPackageItineraryItem item = new TourPackageItineraryItem();
        item.setKind(kind);
        item.setDayNo(dayNo);
        item.setTimeOfDay(timeOfDay);
        item.setSortOrder(sortOrder);
        return item;
    }
}
