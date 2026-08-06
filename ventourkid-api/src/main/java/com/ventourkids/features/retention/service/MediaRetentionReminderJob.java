package com.ventourkids.features.retention.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * Daily D-7 / D-3 / D-1 reminders before MEDIA retention hard-delete.
 */
@Component
public class MediaRetentionReminderJob {

    private static final Logger log = LoggerFactory.getLogger(MediaRetentionReminderJob.class);

    private final MediaRetentionReminderService reminderService;

    public MediaRetentionReminderJob(MediaRetentionReminderService reminderService) {
        this.reminderService = reminderService;
    }

    @Scheduled(cron = "${ventourkids.retention.media-reminder-cron:0 0 9 * * *}")
    public void remindMediaRetention() {
        LocalDate today = LocalDate.now();
        log.info("Media retention reminder job tick — today={}", today);
        reminderService.runReminders(today);
    }
}
