package com.ventourkids.features.authorization.service;

import com.ventourkids.common.exception.AppException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FaceConsentDeadlinePolicyTest {

    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");

    private final FaceConsentDeadlinePolicy policy = new FaceConsentDeadlinePolicy("7,3");

    @Test
    void defaultDeadline_isEndOfDayBeforeFirstReminder() {
        LocalDate tour = LocalDate.of(2026, 8, 12);
        Instant deadline = policy.defaultDeadline(tour);

        assertThat(deadline).isEqualTo(
                LocalDate.of(2026, 8, 4).atTime(23, 59).atZone(VN).toInstant());
    }

    @Test
    void latestAllowedDeadline_isJustBeforeD7Reminder() {
        LocalDate tour = LocalDate.of(2026, 8, 12);
        Instant latest = policy.latestAllowedDeadline(tour);

        assertThat(latest).isEqualTo(
                LocalDate.of(2026, 8, 5).atTime(7, 59, 59).atZone(VN).toInstant());
    }

    @Test
    void validateDeadline_rejectsAfterD7Reminder() {
        LocalDate tour = LocalDate.now(VN).plusDays(30);
        Instant tooLate = tour.minusDays(7).atTime(12, 0).atZone(VN).toInstant();

        assertThatThrownBy(() -> policy.validateDeadline(tour, tooLate))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getCode())
                .isEqualTo("CONSENT_DEADLINE_TOO_LATE");
    }

    @Test
    void validateDeadline_acceptsDefaultDeadline() {
        LocalDate tour = LocalDate.now(VN).plusDays(30);
        policy.validateDeadline(tour, policy.defaultDeadline(tour));
    }

    @Test
    void selectedReminderDays_controlPackageDeadlineInsteadOfGlobalD7() {
        LocalDate tour = LocalDate.now(VN).plusDays(30);
        List<Integer> reminders = List.of(5, 2);

        Instant defaultDeadline = policy.defaultDeadline(tour, reminders);

        assertThat(defaultDeadline).isEqualTo(
                tour.minusDays(6).atTime(23, 59).atZone(VN).toInstant());
        policy.validateDeadline(tour, defaultDeadline, reminders);
        assertThatThrownBy(() -> policy.validateDeadline(
                tour, tour.minusDays(5).atTime(8, 0).atZone(VN).toInstant(), reminders))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getCode())
                .isEqualTo("CONSENT_DEADLINE_TOO_LATE");
    }

    @Test
    void selectedReminderDays_rejectsAnEmptySchedule() {
        assertThatThrownBy(() -> policy.resolveReminderDays(List.of()))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getCode())
                .isEqualTo("CONSENT_FACE_REMINDER_DAYS_INVALID");
    }
}
