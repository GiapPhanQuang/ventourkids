package com.ventourkids.features.analytics.dto;

import java.math.BigDecimal;

public record AnalyticsOverviewResponse(
        BigDecimal totalRevenue,
        long recognizedContractCount,
        long bookingCount,
        Double averageRating,
        long ratingCount,
        String currency,
        /** Retained after late cancel: sum(amount_paid − actual_refund) for EXECUTED cancellations in range. */
        BigDecimal cancellationIncome,
        long cancellationCount) {
}
