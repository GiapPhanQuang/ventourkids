package com.ventourkids.features.booking.dto;

import com.ventourkids.management.activity.entity.ActivityKind;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Package defaults used by the assigned Sales Staff while preparing a proposal. */
public record ProposalTemplateResponse(
        UUID tourPackageId,
        String tourPackageName,
        BigDecimal pricePerStudent,
        List<ItineraryItem> itineraryItems) {

    public record ItineraryItem(
            ActivityKind kind,
            UUID activityId,
            String activityName,
            String destinationName,
            Instant startDatetime) {
    }
}
