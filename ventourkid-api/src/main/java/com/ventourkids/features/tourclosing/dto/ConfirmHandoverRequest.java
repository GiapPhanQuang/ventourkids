package com.ventourkids.features.tourclosing.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/** Confirm student handover for one field unit ({@code operation_vehicles} — replaces dropped groups). */
public record ConfirmHandoverRequest(
        @NotNull UUID operationVehicleId
) {
}
