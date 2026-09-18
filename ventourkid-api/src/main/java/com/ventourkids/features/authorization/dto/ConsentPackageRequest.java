package com.ventourkids.features.authorization.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public record ConsentPackageRequest(
        @NotBlank String version,
        @NotBlank String title,
        @NotBlank String noticeText,
        Instant deadlineAt,
        /** Opt-in scope copy — currently FACE_ATTENDANCE only. */
        @NotNull Map<String, String> scopeDescriptions,
        /** Mandatory GPS / media / livestream tour terms shown to parents. */
        String mandatoryTourTerms,
        /** Per-package D-N schedule for face enrollment reminders; omitted packages use the legacy default. */
        List<Integer> faceEnrollmentReminderDays,
        @NotEmpty Set<UUID> rosterStudentIds,
        /** Per-package reminder time in Vietnam time; legacy day-only values use 08:00. */
        List<FaceEnrollmentReminderSchedule> faceEnrollmentReminders) {}
