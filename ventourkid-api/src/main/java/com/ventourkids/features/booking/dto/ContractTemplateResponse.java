package com.ventourkids.features.booking.dto;

import com.ventourkids.features.booking.entity.ContractTemplateStatus;

import java.time.Instant;
import java.util.UUID;

public record ContractTemplateResponse(
        UUID id,
        String name,
        int version,
        ContractTemplateStatus status,
        String content,
        Instant createdAt,
        Instant updatedAt) {
}
