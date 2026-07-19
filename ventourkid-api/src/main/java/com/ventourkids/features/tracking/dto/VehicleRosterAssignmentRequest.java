package com.ventourkids.features.tracking.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record VehicleRosterAssignmentRequest(@NotNull UUID rosterStudentId) {
}
