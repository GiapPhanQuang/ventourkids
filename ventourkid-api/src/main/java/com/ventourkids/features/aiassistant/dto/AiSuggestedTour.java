package com.ventourkids.features.aiassistant.dto;

/**
 * Clickable tour suggestion attached to an AI chat answer.
 */
public record AiSuggestedTour(
        String id,
        String name,
        String path,
        String priceFrom,
        String destination
) {
    public static AiSuggestedTour publicPackage(String id, String name, String priceFrom, String destination) {
        return new AiSuggestedTour(
                id,
                name,
                "/tour-packages/" + id,
                priceFrom,
                destination
        );
    }

    public static AiSuggestedTour schoolBooking(String bookingId, String name) {
        return new AiSuggestedTour(
                bookingId,
                name,
                "/school-rep/bookings/" + bookingId,
                null,
                null
        );
    }
}
