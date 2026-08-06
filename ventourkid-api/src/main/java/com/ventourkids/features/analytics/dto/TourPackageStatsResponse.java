package com.ventourkids.features.analytics.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record TourPackageStatsResponse(
        List<TourPackageStatItem> packages) {

    public record TourPackageStatItem(
            UUID tourPackageId,
            String packageName,
            long bookingCount,
            long confirmedCount,
            BigDecimal revenue,
            Double averageRating,
            long ratingCount) {
    }
}
