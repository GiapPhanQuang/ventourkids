package com.ventourkids.features.booking.dto;

import com.ventourkids.features.booking.entity.TourCancellationGrounds;
import jakarta.validation.constraints.NotBlank;

/** School or Sales request to cancel a confirmed/accepted tour. */
public record RequestTourCancellationRequest(
        TourCancellationGrounds grounds,
        @NotBlank String reason,
        String requestedBy,
        String requestChannel) {
}
