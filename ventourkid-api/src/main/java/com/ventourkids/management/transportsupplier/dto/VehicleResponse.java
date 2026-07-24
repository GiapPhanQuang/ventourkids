package com.ventourkids.management.transportsupplier.dto;

import com.ventourkids.management.transportsupplier.entity.VehicleStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record VehicleResponse(
        UUID id,
        String plateNumber,
        VehicleStatus status,
        String vehicleTypeName,
        Integer capacity,
        BigDecimal lastUpdatedPrice,
        UUID providerId,
        String providerName,
        Instant createdAt,
        Instant updatedAt) {
}
