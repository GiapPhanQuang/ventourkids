package com.ventourkids.features.tourclosing.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record ConfirmFinalAttendanceRequest(
        @NotNull UUID sessionId
) {
}
