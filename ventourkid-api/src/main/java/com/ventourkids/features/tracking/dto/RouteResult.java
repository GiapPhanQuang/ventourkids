package com.ventourkids.features.tracking.dto;

public record RouteResult(
        boolean success,
        Integer distanceMeters,
        Integer durationSeconds,
        String provider,
        String errorMessage) {

    public static RouteResult unavailable(String errorMessage) {
        return new RouteResult(false, null, null, "TrackAsia", errorMessage);
    }
}
