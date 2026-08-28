package com.ventourkids.management.tourcatalog;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.management.activity.entity.ActivityKind;
import com.ventourkids.management.tourcatalog.entity.TourPackageItineraryItem;
import org.springframework.http.HttpStatus;
import org.springframework.util.StringUtils;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Validates that NORMAL itinerary stops do not interleave destinations within the same day.
 */
public final class TourPackageItineraryValidation {

    public static final String INTERLEAVED_MESSAGE =
            "Lịch trình không hợp lệ: trong cùng một ngày, không được xen kẽ hoạt động giữa các địa điểm. "
                    + "Hãy hoàn thành tất cả hoạt động tại một địa điểm trước khi chuyển sang địa điểm khác.";

    public record ScheduleStop(int dayNo, LocalTime timeOfDay, int sortOrder, String destinationKey) {
    }

    private TourPackageItineraryValidation() {
    }

    public static void assertNoDestinationInterleaving(List<ScheduleStop> stops) {
        if (stops == null || stops.isEmpty()) {
            return;
        }

        Map<Integer, List<ScheduleStop>> byDay = stops.stream()
                .collect(Collectors.groupingBy(ScheduleStop::dayNo));

        for (List<ScheduleStop> dayStops : byDay.values()) {
            List<ScheduleStop> sorted = new ArrayList<>(dayStops);
            sorted.sort(Comparator
                    .comparingInt(ScheduleStop::dayNo)
                    .thenComparing(ScheduleStop::timeOfDay, Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparingInt(ScheduleStop::sortOrder));

            String currentDest = null;
            Set<String> finished = new HashSet<>();
            for (ScheduleStop stop : sorted) {
                String dest = stop.destinationKey();
                if (!StringUtils.hasText(dest)) {
                    continue;
                }
                if (!dest.equals(currentDest)) {
                    if (finished.contains(dest)) {
                        throw new AppException("PKG_ITINERARY_DESTINATION_INTERLEAVED", INTERLEAVED_MESSAGE,
                                HttpStatus.BAD_REQUEST);
                    }
                    if (currentDest != null) {
                        finished.add(currentDest);
                    }
                    currentDest = dest;
                }
            }
        }
    }

    public static List<ScheduleStop> fromItems(List<TourPackageItineraryItem> items) {
        if (items == null || items.isEmpty()) {
            return List.of();
        }
        return items.stream()
                .filter(item -> item.getKind() == null || item.getKind() == ActivityKind.NORMAL)
                .map(item -> new ScheduleStop(
                        item.getDayNo(),
                        item.getTimeOfDay(),
                        item.getSortOrder(),
                        destinationKey(item)))
                .filter(stop -> StringUtils.hasText(stop.destinationKey()))
                .toList();
    }

    public static String destinationKey(TourPackageItineraryItem item) {
        if (item.getActivity() != null && item.getActivity().getDestination() != null) {
            return item.getActivity().getDestination().getId().toString();
        }
        return "";
    }
}
