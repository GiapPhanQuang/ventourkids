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

    public FaceConsentDeadlinePolicy(
            @Value("${app.face-enrollment.reminder-days:7,3}") String reminderDaysConfig) {
        this.maxReminderDay = parseMaxReminderDay(reminderDaysConfig);
    }

    public int maxReminderDay() {
        return maxReminderDay;
    }

    /** Suggested default: 23:59 VN on the day before the first D-N reminder date. */
    public Instant defaultDeadline(LocalDate plannedDate) {
        if (plannedDate == null) {
            return null;
        }
        return plannedDate.minusDays(maxReminderDay + 1L)
                .atTime(23, 59)
                .atZone(ZONE)
                .toInstant();
    }

    /** Latest allowed instant — one second before D-N reminder at 08:00 VN. */
    public Instant latestAllowedDeadline(LocalDate plannedDate) {
        if (plannedDate == null) {
            return null;
        }
        return plannedDate.minusDays(maxReminderDay)
                .atTime(REMINDER_TIME)
                .atZone(ZONE)
                .toInstant()
                .minusSeconds(1);
    }

    public void validateDeadline(LocalDate plannedDate, Instant deadlineAt) {
        if (plannedDate == null) {
            throw new AppException("CONSENT_PLAN_DATE_REQUIRED",
                    "Operation plan must have a planned tour date before sending consent",
                    HttpStatus.UNPROCESSABLE_ENTITY);
        }
        if (deadlineAt == null) {
            throw new AppException("CONSENT_DEADLINE_REQUIRED",
                    "Consent response deadline is required", HttpStatus.BAD_REQUEST);
        }
        Instant latest = latestAllowedDeadline(plannedDate);
        if (deadlineAt.isAfter(latest)) {
            ZonedDateTime latestLocal = latest.atZone(ZONE);
            throw new AppException(
                    "CONSENT_DEADLINE_TOO_LATE",
                    "Hạn phản hồi phải trước nhắc đăng ký khuôn mặt D-"
                            + maxReminderDay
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

    static int parseMaxReminderDay(String config) {
        if (config == null || config.isBlank()) {
            return 7;
        }
        return Arrays.stream(config.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .mapToInt(Integer::parseInt)
                .max()
                .orElse(7);
    }
}
