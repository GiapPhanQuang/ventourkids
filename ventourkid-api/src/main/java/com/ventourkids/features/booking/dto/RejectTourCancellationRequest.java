package com.ventourkids.features.booking.dto;

import jakarta.validation.constraints.NotBlank;

public record RejectTourCancellationRequest(
        @NotBlank String rejectionReason) {
}
