package com.ventourkids.management.tourcatalog;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.management.activity.entity.ActivityKind;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TourPackageItineraryValidationTest {

    @Test
    void assertNoDestinationInterleaving_shouldRejectInterleavedDestinationsOnSameDay() {
        List<TourPackageItineraryValidation.ScheduleStop> stops = List.of(
                stop(1, LocalTime.of(8, 0), 0, "dest-1"),
                stop(1, LocalTime.of(10, 0), 1, "dest-2"),
                stop(1, LocalTime.of(14, 0), 2, "dest-1"));

        assertThatThrownBy(() -> TourPackageItineraryValidation.assertNoDestinationInterleaving(stops))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("không được xen kẽ");
    }

    @Test
    void assertNoDestinationInterleaving_shouldAllowContiguousDestinationBlocks() {
        List<TourPackageItineraryValidation.ScheduleStop> stops = List.of(
                stop(1, LocalTime.of(8, 0), 0, "dest-1"),
                stop(1, LocalTime.of(14, 0), 1, "dest-1"),
                stop(1, LocalTime.of(16, 0), 2, "dest-2"));

        assertThatCode(() -> TourPackageItineraryValidation.assertNoDestinationInterleaving(stops))
                .doesNotThrowAnyException();
    }

    @Test
    void assertNoDestinationInterleaving_shouldResetAcrossDays() {
        List<TourPackageItineraryValidation.ScheduleStop> stops = List.of(
                stop(1, LocalTime.of(8, 0), 0, "dest-1"),
                stop(1, LocalTime.of(10, 0), 1, "dest-2"),
                stop(2, LocalTime.of(8, 0), 2, "dest-1"));

        assertThatCode(() -> TourPackageItineraryValidation.assertNoDestinationInterleaving(stops))
                .doesNotThrowAnyException();
    }

    private static TourPackageItineraryValidation.ScheduleStop stop(
            int dayNo,
            LocalTime timeOfDay,
            int sortOrder,
            String destinationKey) {
        return new TourPackageItineraryValidation.ScheduleStop(dayNo, timeOfDay, sortOrder, destinationKey);
    }
}
