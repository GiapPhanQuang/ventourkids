package com.ventourkids.management.transportsupplier.dto;

import com.ventourkids.management.transportsupplier.entity.TransportProviderStatus;

import java.time.Instant;
import java.util.UUID;

public record TransportProviderResponse(
        UUID id,
        String name,
        String contactPersonFullName,
        String contactPersonGender,
        String contact,
        String address,
        TransportProviderStatus status,
        Instant createdAt,
        Instant updatedAt) {
}
