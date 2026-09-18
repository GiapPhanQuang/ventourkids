package com.ventourkids.management.operationplan.dto;

import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.tourguide.dto.TourGuideResponse;
import com.ventourkids.management.tourguide.entity.TourGuideStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Tour-guide search row scoped to a candidate operation plan — includes busy / overlap flags.
 */
public record TourGuideAvailabilityResponse(
        UUID id,
        String guideCode,
        TourGuideStatus status,
        String licenseUrl,
        Map<String, Object> attrs,
        UUID accountId,
        String fullName,
        String email,
        String phoneNumber,
        Instant createdAt,
        Instant updatedAt,
        /** AVAILABLE | ASSIGNED | TIME_OVERLAP | IN_PROGRESS */
        String availabilityStatus,
        boolean available,
        boolean assignedElsewhere,
        boolean timeOverlap,
        boolean inProgressElsewhere,
        String summary,
        List<Conflict> conflicts,
        /** True when intent=PLACE and status is TIME_OVERLAP or IN_PROGRESS. */
        boolean placeBlocked,
        String placeBlockReason) {

    public record Conflict(
            UUID operationPlanId,
            LocalDate plannedDate,
            OperationPlanStatus planStatus,
            Instant windowStart,
            Instant windowEnd,
            boolean inProgress,
            boolean timeOverlap,
            String source) {
    }

    public static TourGuideAvailabilityResponse from(
            TourGuideResponse guide,
            String availabilityStatus,
            boolean available,
            boolean assignedElsewhere,
            boolean timeOverlap,
            boolean inProgressElsewhere,
            String summary,
            List<Conflict> conflicts,
            boolean placeBlocked,
            String placeBlockReason) {
        return new TourGuideAvailabilityResponse(
                guide.id(),
                guide.guideCode(),
                guide.status(),
                guide.licenseUrl(),
                guide.attrs(),
                guide.accountId(),
                guide.fullName(),
                guide.email(),
                guide.phoneNumber(),
                guide.createdAt(),
                guide.updatedAt(),
                availabilityStatus,
                available,
                assignedElsewhere,
                timeOverlap,
                inProgressElsewhere,
                summary,
                conflicts,
                placeBlocked,
                placeBlockReason);
    }
}
