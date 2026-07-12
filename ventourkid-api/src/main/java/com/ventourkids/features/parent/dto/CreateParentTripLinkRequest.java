package com.ventourkids.features.parent.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record CreateParentTripLinkRequest(
        @NotNull UUID operationPlanId,
        @NotNull UUID rosterStudentId,
        String guardianName,
        String relationship,
        String phone,
        String note
) {
}
