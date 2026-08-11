package com.ventourkids.features.authorization.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.authorization.dto.FaceEnrollmentReminderSchedule;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Consent package defaults and basic deadline validation. */
@Component
public class FaceConsentDeadlinePolicy {

    private static final Pattern TIME_PATTERN = Pattern.compile("(\\d{1,2})\\s*:\\s*(\\d{2})");

    private final List<Integer> defaultReminderDays;

    public FaceConsentDeadlinePolicy(
            @Value("${app.face-enrollment.reminder-days:7,3}") String reminderDaysConfig) {
        this.defaultReminderDays = parseReminderDays(reminderDaysConfig);
    }

    /** Legacy default for packages created before per-package reminder scheduling was introduced. */
    public List<Integer> defaultReminderDays() {
        return defaultReminderDays;
    }

    /** Validates and normalizes the D-N reminder schedule selected for one consent package. */
    public List<Integer> resolveReminderDays(List<Integer> requestedDays) {
        if (requestedDays == null) {
            return defaultReminderDays();
        }
        List<Integer> normalized = requestedDays.stream()
                .filter(day -> day != null)
                .distinct()
                .sorted(java.util.Comparator.reverseOrder())
                .toList();
        if (normalized.isEmpty() || normalized.stream().anyMatch(day -> day <= 0)) {
            throw new AppException("CONSENT_FACE_REMINDER_DAYS_INVALID",
                    "Face enrollment reminder days must be a non-empty list of positive D-N values",
                    HttpStatus.BAD_REQUEST);
        }
        return normalized;
    }

    /** Converts the request to a normalized per-package Vietnam-time schedule. */
    public List<FaceEnrollmentReminderSchedule> resolveReminderSchedule(
            List<FaceEnrollmentReminderSchedule> requestedSchedule, List<Integer> legacyDays) {
        if (requestedSchedule == null) {
            return resolveReminderDays(legacyDays).stream()
                    .map(day -> new FaceEnrollmentReminderSchedule(day, "08:00"))
                    .toList();
        }
        List<FaceEnrollmentReminderSchedule> normalized = requestedSchedule.stream()
                .filter(item -> item != null && item.daysBefore() != null && item.daysBefore() > 0)
                .map(item -> new FaceEnrollmentReminderSchedule(item.daysBefore(), normalizeTime(item.time())))
                .sorted(java.util.Comparator.comparing(FaceEnrollmentReminderSchedule::daysBefore).reversed())
                .toList();
        if (normalized.isEmpty() || normalized.stream().map(FaceEnrollmentReminderSchedule::daysBefore).distinct().count() != normalized.size()) {
            throw new AppException("CONSENT_FACE_REMINDERS_INVALID",
                    "Face enrollment reminders must contain one positive D-N value with a valid HH:mm time",
                    HttpStatus.BAD_REQUEST);
        }
        return normalized;
    }

    /** Suggested default: 23:59 VN on the day before the first D-N reminder date. */
    public Instant defaultDeadline(LocalDate plannedDate) {
        return defaultDeadline(plannedDate, defaultReminderDays());
    }

    public Instant defaultDeadline(LocalDate plannedDate, List<Integer> reminderDays) {
        if (plannedDate == null) {
            return null;
        }
        int firstReminderDay = resolveReminderDays(reminderDays).stream().mapToInt(Integer::intValue).max().orElse(7);
        return plannedDate.minusDays(firstReminderDay + 1L)
                .atTime(23, 59)
                .atZone(java.time.ZoneId.of("Asia/Ho_Chi_Minh"))
                .toInstant();
    }

    public Instant defaultDeadline(LocalDate plannedDate, List<FaceEnrollmentReminderSchedule> reminderSchedule, boolean scheduleProvided) {
        List<FaceEnrollmentReminderSchedule> schedule = resolveReminderSchedule(reminderSchedule, null);
        int firstReminderDay = schedule.stream().mapToInt(FaceEnrollmentReminderSchedule::daysBefore).max().orElse(7);
        return plannedDate == null ? null : plannedDate.minusDays(firstReminderDay + 1L)
                .atTime(23, 59).atZone(java.time.ZoneId.of("Asia/Ho_Chi_Minh")).toInstant();
    }
    }

    public void validateDeadline(LocalDate plannedDate, Instant deadlineAt) {
        validateDeadline(plannedDate, deadlineAt, defaultReminderDays());
    }

    public void validateDeadline(LocalDate plannedDate, Instant deadlineAt, List<Integer> reminderDays) {
        if (plannedDate == null) {
            throw new AppException("CONSENT_PLAN_DATE_REQUIRED",
                    "Operation plan must have a planned tour date before sending consent",
                    HttpStatus.UNPROCESSABLE_ENTITY);
        }
        if (deadlineAt == null) {
            throw new AppException("CONSENT_DEADLINE_REQUIRED",
                    "Consent response deadline is required", HttpStatus.BAD_REQUEST);
        }
        if (!deadlineAt.isAfter(Instant.now())) {
            throw new AppException("CONSENT_DEADLINE_PAST",
                    "Hạn phản hồi phải ở tương lai", HttpStatus.BAD_REQUEST);
        }
    }

    private static List<Integer> parseReminderDays(String config) {
        if (config == null || config.isBlank()) {
            return List.of(7, 3);
        }
        List<Integer> days = Arrays.stream(config.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .mapToInt(Integer::parseInt)
                .filter(day -> day > 0)
                .boxed()
                .distinct()
                .sorted(java.util.Comparator.reverseOrder())
                .toList();
        return days.isEmpty() ? List.of(7, 3) : days;
    }

    private static String normalizeTime(String value) {
        if (value == null || value.isBlank()) {
            return "08:00";
        }
        Matcher matcher = TIME_PATTERN.matcher(value);
        if (!matcher.find()) {
            throw new AppException("CONSENT_FACE_REMINDERS_INVALID",
                    "Face enrollment reminder time must use HH:mm", HttpStatus.BAD_REQUEST);
        }
        int hour = Integer.parseInt(matcher.group(1));
        int minute = Integer.parseInt(matcher.group(2));
        if (hour > 23 || minute > 59) {
            throw new AppException("CONSENT_FACE_REMINDERS_INVALID",
                    "Face enrollment reminder time must use HH:mm", HttpStatus.BAD_REQUEST);
        }
        return String.format("%02d:%02d", hour, minute);
    }
}
