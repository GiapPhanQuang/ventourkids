package com.ventourkids.features.authorization.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public record ConsentPackageRequest(
        @NotBlank String version,
        @NotBlank String title,
        @NotBlank String noticeText,
        Instant deadlineAt,
        @NotNull Map<String, String> scopeDescriptions,
        @NotEmpty Set<UUID> rosterStudentIds) {}
