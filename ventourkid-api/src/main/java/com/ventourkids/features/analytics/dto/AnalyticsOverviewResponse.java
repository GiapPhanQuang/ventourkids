package com.ventourkids.features.analytics.dto;

import java.math.BigDecimal;

public record AnalyticsOverviewResponse(
        BigDecimal totalRevenue,
        long recognizedContractCount,
        long bookingCount,
        Double averageRating,
        long ratingCount,
        String currency) {
}
