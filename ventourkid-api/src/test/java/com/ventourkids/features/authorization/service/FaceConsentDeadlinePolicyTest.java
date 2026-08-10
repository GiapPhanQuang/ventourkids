package com.ventourkids.features.authorization.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.authorization.dto.FaceEnrollmentReminderSchedule;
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
    void validateDeadline_acceptsDeadlineAfterFirstReminder() {
        LocalDate tour = LocalDate.now(VN).plusDays(30);
        Instant afterFirstReminder = tour.minusDays(7).atTime(12, 0).atZone(VN).toInstant();

        policy.validateDeadline(tour, afterFirstReminder);
    }

    @Test
    void validateDeadline_acceptsDefaultDeadline() {
        LocalDate tour = LocalDate.now(VN).plusDays(30);
        policy.validateDeadline(tour, policy.defaultDeadline(tour));
    }

    @Test
    void selectedReminderDays_controlOnlySuggestedDeadline() {
        LocalDate tour = LocalDate.now(VN).plusDays(30);
        List<Integer> reminders = List.of(5, 2);

        Instant defaultDeadline = policy.defaultDeadline(tour, reminders);

        assertThat(defaultDeadline).isEqualTo(
                tour.minusDays(6).atTime(23, 59).atZone(VN).toInstant());
        policy.validateDeadline(tour, defaultDeadline, reminders);
        policy.validateDeadline(tour, tour.minusDays(5).atTime(8, 0).atZone(VN).toInstant(), reminders);
    }

    @Test
    void selectedReminderDays_rejectsAnEmptySchedule() {
        assertThatThrownBy(() -> policy.resolveReminderDays(List.of()))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getCode())
                .isEqualTo("CONSENT_FACE_REMINDER_DAYS_INVALID");
    }

    @Test
    void reminderSchedule_acceptsLeadingZeroHourAndMinute() {
        assertThat(policy.resolveReminderSchedule(
                List.of(new FaceEnrollmentReminderSchedule(2, "02:52")), null))
                .containsExactly(new FaceEnrollmentReminderSchedule(2, "02:52"));
    }

    @Test
    void reminderSchedule_normalizesLocaleTimeDecorations() {
        assertThat(policy.resolveReminderSchedule(
                List.of(new FaceEnrollmentReminderSchedule(2, "02:52 AM")), null))
                .containsExactly(new FaceEnrollmentReminderSchedule(2, "02:52"));
    }
}
