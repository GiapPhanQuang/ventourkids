package com.ventourkids.features.authorization.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Periodically materializes FACE_ATTENDANCE declines for students past the consent package deadline.
 */
@Component
public class FaceConsentDeadlineJob {

    private static final Logger log = LoggerFactory.getLogger(FaceConsentDeadlineJob.class);

    private final FaceConsentDeadlineService faceConsentDeadlineService;

    public FaceConsentDeadlineJob(FaceConsentDeadlineService faceConsentDeadlineService) {
        this.faceConsentDeadlineService = faceConsentDeadlineService;
    }

    @Scheduled(cron = "${app.face-consent.deadline-decline-cron:0 * * * * *}")
    public void declineOverdueFaceConsents() {
        int declined = faceConsentDeadlineService.autoDeclineOverdueFaceConsents();
        log.info("FACE consent deadline job completed: auto-declined={}", declined);
    }
}
