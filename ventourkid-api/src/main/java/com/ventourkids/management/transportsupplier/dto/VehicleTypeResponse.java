package com.ventourkids.management.transportsupplier.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record VehicleTypeResponse(
        UUID id,
        String name,
        Integer capacity,
        BigDecimal lastUpdatedPrice,
        Instant createdAt,
        Instant updatedAt) {
}
