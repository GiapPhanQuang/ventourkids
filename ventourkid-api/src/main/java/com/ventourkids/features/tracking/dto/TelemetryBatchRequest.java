package com.ventourkids.features.tracking.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record TelemetryBatchRequest(
        @NotEmpty @Size(max = 200) List<@Valid RestTelemetryRequest> events) {
}

