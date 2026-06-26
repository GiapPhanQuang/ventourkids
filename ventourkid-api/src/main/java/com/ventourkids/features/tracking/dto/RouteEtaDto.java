package com.ventourkids.features.tracking.dto;

public record RouteEtaDto(
        Integer distanceMeters,
        Integer durationSeconds,
        String etaLabel,
        boolean degraded) {
}
