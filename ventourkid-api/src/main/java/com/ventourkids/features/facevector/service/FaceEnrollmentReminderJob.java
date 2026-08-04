package com.ventourkids.features.facevector.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * Daily cron: remind sale, lead operator, and vehicle teachers when consented face enrollments are still missing.
 */
@Component
public class FaceEnrollmentReminderJob {

    private final FaceEnrollmentReminderService reminderService;

    public FaceEnrollmentReminderJob(FaceEnrollmentReminderService reminderService) {
        this.reminderService = reminderService;
    }

    @Scheduled(cron = "${app.face-enrollment.reminder-cron:0 0 8 * * *}")
    public void remindMissingFaceEnrollments() {
        reminderService.runReminders(LocalDate.now());
    }
}
