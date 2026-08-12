package com.ventourkids.features.attendance.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record PreTripChecklistResponse(
        UUID tourId,
        boolean confirmed,
        Instant confirmedAt,
        UUID confirmedBy,
        List<PreTripChecklistItemResponse> items
) {
}
