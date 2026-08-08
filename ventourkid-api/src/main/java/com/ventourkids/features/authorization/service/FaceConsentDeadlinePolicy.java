package com.ventourkids.features.authorization.service;

import com.ventourkids.common.exception.AppException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Consent package deadline must close before the first face-enrollment reminder (D-N at 08:00 VN).
 */
@Component
public class FaceConsentDeadlinePolicy {

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final LocalTime REMINDER_TIME = LocalTime.of(8, 0);
    private static final DateTimeFormatter DISPLAY_FMT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.forLanguageTag("vi-VN"));

    private final int maxReminderDay;
    private final List<Integer> defaultReminderDays;

    public FaceConsentDeadlinePolicy(
            @Value("${app.face-enrollment.reminder-days:7,3}") String reminderDaysConfig) {
        this.defaultReminderDays = parseReminderDays(reminderDaysConfig);
        this.maxReminderDay = defaultReminderDays.stream().mapToInt(Integer::intValue).max().orElse(7);
    }

    public int maxReminderDay() {
        return maxReminderDay;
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

    /** Suggested default: 23:59 VN on the day before the first D-N reminder date. */
    public Instant defaultDeadline(LocalDate plannedDate) {
        return defaultDeadline(plannedDate, defaultReminderDays());
    }

    public Instant defaultDeadline(LocalDate plannedDate, List<Integer> reminderDays) {
        if (plannedDate == null) {
            return null;
        }
        int firstReminderDay = resolveReminderDays(reminderDays).stream().mapToInt(Integer::intValue).max().orElse(maxReminderDay);
        return plannedDate.minusDays(firstReminderDay + 1L)
                .atTime(23, 59)
                .atZone(ZONE)
                .toInstant();
    }

    /** Latest allowed instant — one second before D-N reminder at 08:00 VN. */
    public Instant latestAllowedDeadline(LocalDate plannedDate) {
        return latestAllowedDeadline(plannedDate, maxReminderDay);
    }

    private Instant latestAllowedDeadline(LocalDate plannedDate, int reminderDay) {
        if (plannedDate == null) {
            return null;
        }
        return plannedDate.minusDays(reminderDay)
                .atTime(REMINDER_TIME)
                .atZone(ZONE)
                .toInstant()
                .minusSeconds(1);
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
        int firstReminderDay = resolveReminderDays(reminderDays).stream().mapToInt(Integer::intValue).max().orElse(maxReminderDay);
        Instant latest = latestAllowedDeadline(plannedDate, firstReminderDay);
        if (deadlineAt.isAfter(latest)) {
            ZonedDateTime latestLocal = latest.atZone(ZONE);
            throw new AppException(
                    "CONSENT_DEADLINE_TOO_LATE",
                    "Hạn phản hồi phải trước nhắc đăng ký khuôn mặt D-"
                            + firstReminderDay
                            + " (tối đa "
                            + DISPLAY_FMT.format(latestLocal)
                            + ")",
                    HttpStatus.UNPROCESSABLE_ENTITY);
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
}
