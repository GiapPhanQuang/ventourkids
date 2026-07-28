package com.ventourkids.management.tourcatalog.dto;

import java.math.BigDecimal;
import java.util.List;

import java.util.UUID;

/**
 * Public (guest-facing) payload — deliberately excludes internal fields
 * (createdBy/updatedBy staff profile ids, status: everything returned here is
 * PUBLISHED by invariant). {@code destinationNames} is derived from itinerary
 * → activity → destination; {@code itineraryItems} included per the approved
 * EDS-003 §4 G2 amendment (ADR-09, BR-04/BR-54/BR-69).
 */
public record PublicTourPackageResponse(
        UUID id,
        String name,
        String targetGrade,
        String description,
        Integer durationDays,
        Integer minCapacity,
        Integer maxCapacity,
        BigDecimal basePrice,
        List<TourPackageImageResponse> images,
        List<String> destinationNames,
        List<String> tagNames,
        List<PublicItineraryItemResponse> itineraryItems) {

    /** Itinerary preview entry — relative schedule only (day in package + clock). */
    public record PublicItineraryItemResponse(
            int dayNo,
            @com.fasterxml.jackson.annotation.JsonFormat(pattern = "HH:mm") java.time.LocalTime timeOfDay,
            String activityName,
            String destinationName) {
    }
}
