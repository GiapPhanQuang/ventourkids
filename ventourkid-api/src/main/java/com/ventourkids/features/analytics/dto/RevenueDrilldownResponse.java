package com.ventourkids.features.analytics.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Drill-down: recognized contracts in a calendar month (VN timezone). */
public record RevenueDrilldownResponse(
        int year,
        int month,
        List<RevenueDrilldownItem> items) {

    public record RevenueDrilldownItem(
            UUID contractId,
            UUID bookingId,
            UUID tourPackageId,
            String packageName,
            String schoolName,
            BigDecimal confirmedTotalAmount,
            String currency,
            Instant revenueRecognizedAt) {
    }
}
