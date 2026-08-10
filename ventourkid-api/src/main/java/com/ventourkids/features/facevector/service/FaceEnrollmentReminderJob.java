package com.ventourkids.features.facevector.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.ZoneId;
import java.time.ZonedDateTime;

/** Checks each minute so per-package face-enrollment reminder times can be honored. */
@Component
public class FaceEnrollmentReminderJob {

    private static final Logger log = LoggerFactory.getLogger(FaceEnrollmentReminderJob.class);
    private static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final FaceEnrollmentReminderService reminderService;

    public FaceEnrollmentReminderJob(FaceEnrollmentReminderService reminderService) {
        this.reminderService = reminderService;
    }

    @Scheduled(cron = "${app.face-enrollment.reminder-cron:0 * * * * *}")
    public void remindMissingFaceEnrollments() {
        ZonedDateTime now = ZonedDateTime.now(VIETNAM_ZONE);
        log.info("Face enrollment reminder job tick at {}", now);
        reminderService.runReminders(now);
    }
}
