package com.ventourkids.features.tracking.dto;

public record GeocodingResult(
        boolean success,
        String formattedAddress,
        String provider,
        String errorMessage) {

    public static GeocodingResult unavailable(String errorMessage) {
        return new GeocodingResult(false, null, "TrackAsia", errorMessage);
    }
}
