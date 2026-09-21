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
        long cancellationCount,
        /** Bookings in the same date window used as the conversion denominator. */
        long eligibleBookingCount,
        /** Distinct bookings in that window that already have a recognized, non-cancelled contract. Never exceeds eligibleBookingCount. */
        long convertedBookingCount) {
}
