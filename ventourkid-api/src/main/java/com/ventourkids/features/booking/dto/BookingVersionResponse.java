package com.ventourkids.features.booking.dto;

import com.ventourkids.features.booking.entity.BookingVersionStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record BookingVersionResponse(
        UUID id,
        UUID bookingId,
        int versionNo,
        BookingVersionStatus status,
        int numberOfStudents,
        int numberOfTourGuides,
        int numberOfTrackers,
        int numberOfVehicles,
        String vehicleType,
        BigDecimal pricePerStudent,
        BigDecimal depositPercent,
        BigDecimal depositAmount,
        String otherInfo,
        List<ItineraryItem> itineraryItems,
        Instant createdAt,
        Instant updatedAt) {

    /** Resolved itinerary slot: activity + destination names for display. */
    public record ItineraryItem(
            UUID activityId,
            String activityName,
            UUID destinationId,
            String destinationName,
            Instant startDatetime) {
    }
}
