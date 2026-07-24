package com.ventourkids.management.tourcatalog.dto;

import com.ventourkids.management.tourcatalog.entity.TourPackageStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Staff-facing response payload (KTBMS-TOURPACKAGE-EDS-001 §8.2). Includes
 * status and itinerary count — internal fields never exposed publicly live in
 * the entity only.
 */
public record TourPackageResponse(
        UUID id,
        String name,
        String targetGrade,
        String description,
        Integer durationDays,
        Integer minCapacity,
        Integer maxCapacity,
        BigDecimal basePrice,
        TourPackageStatus status,
        List<TourPackageImageResponse> images,
        List<String> tagNames,
        int itineraryItemCount,
        Instant createdAt,
        Instant updatedAt) {
}
