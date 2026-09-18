package com.ventourkids.management.admin.dto;

import jakarta.validation.constraints.NotNull;

public record UpdateDeveloperModeRequest(@NotNull Boolean enabled) {
}
