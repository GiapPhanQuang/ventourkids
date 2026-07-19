package com.ventourkids.features.tracking.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record OperationVehicleRequest(
        @NotBlank @Size(max = 80) String vehicleCode,
        @Size(max = 30) String plateNumber,
        @NotBlank @Size(max = 100) String vehicleType,
        @Min(1) Integer capacity) {
}
