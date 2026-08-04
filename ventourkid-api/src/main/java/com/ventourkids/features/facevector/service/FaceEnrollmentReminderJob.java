package com.ventourkids.features.facevector.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * Daily cron: remind sale, lead operator, and vehicle teachers when consented face enrollments are still missing.
 */
@Component
public class FaceEnrollmentReminderJob {

    private static final Logger log = LoggerFactory.getLogger(FaceEnrollmentReminderJob.class);

    private final FaceEnrollmentReminderService reminderService;

    public FaceEnrollmentReminderJob(FaceEnrollmentReminderService reminderService) {
        this.reminderService = reminderService;
    }

    @Scheduled(cron = "${app.face-enrollment.reminder-cron:0 0 8 * * *}")
    public void remindMissingFaceEnrollments() {
        LocalDate today = LocalDate.now();
        log.info("Face enrollment reminder job tick — today={}", today);
        reminderService.runReminders(today);
    }
}
