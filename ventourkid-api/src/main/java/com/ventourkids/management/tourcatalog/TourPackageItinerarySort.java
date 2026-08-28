package com.ventourkids.management.tourcatalog;

import com.ventourkids.management.activity.entity.ActivityKind;
import com.ventourkids.management.tourcatalog.entity.TourPackageItineraryItem;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Timeline ordering for package itinerary stops: PICKUP first, DROPOFF last,
 * NORMAL stops by {@code dayNo} then {@code timeOfDay}, with {@code sortOrder} as tie-breaker.
 */
public final class TourPackageItinerarySort {

    private TourPackageItinerarySort() {
    }

    public static Comparator<TourPackageItineraryItem> comparator() {
        return TourPackageItinerarySort::compare;
    }

    public static int compare(TourPackageItineraryItem left, TourPackageItineraryItem right) {
        int leftRank = kindRank(left.getKind());
        int rightRank = kindRank(right.getKind());

        if (leftRank == 0 && rightRank != 0) {
            return -1;
        }
        if (rightRank == 0 && leftRank != 0) {
            return 1;
        }
        if (leftRank == 2 && rightRank != 2) {
            return 1;
        }
        if (rightRank == 2 && leftRank != 2) {
            return -1;
        }

        int day = Integer.compare(left.getDayNo(), right.getDayNo());
        if (day != 0) {
            return day;
        }

        int time = Comparator.nullsLast(Comparator.<java.time.LocalTime>naturalOrder())
                .compare(left.getTimeOfDay(), right.getTimeOfDay());
        if (time != 0) {
            return time;
        }

        int kind = Integer.compare(leftRank, rightRank);
        if (kind != 0) {
            return kind;
        }

        return Integer.compare(left.getSortOrder(), right.getSortOrder());
    }

    public static List<TourPackageItineraryItem> sort(List<TourPackageItineraryItem> items) {
        if (items == null || items.isEmpty()) {
            return List.of();
        }
        List<TourPackageItineraryItem> sorted = new ArrayList<>(items);
        sorted.sort(comparator());
        return sorted;
    }

    private static int kindRank(ActivityKind kind) {
        ActivityKind resolved = kind != null ? kind : ActivityKind.NORMAL;
        return switch (resolved) {
            case PICKUP -> 0;
            case NORMAL -> 1;
            case DROPOFF -> 2;
        };
    }
}
