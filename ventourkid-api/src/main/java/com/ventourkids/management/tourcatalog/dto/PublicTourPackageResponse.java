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

    /**
     * Public itinerary stop — relative schedule (day in package + clock).
     * {@code title} is the display label (item title when set, else activity / anchor defaults).
     */
    public record PublicItineraryItemResponse(
            UUID id,
            int dayNo,
            @com.fasterxml.jackson.annotation.JsonFormat(pattern = "HH:mm") java.time.LocalTime timeOfDay,
            String kind,
            String title,
            String activityName,
            String destinationName,
            String description) {
    }
}
