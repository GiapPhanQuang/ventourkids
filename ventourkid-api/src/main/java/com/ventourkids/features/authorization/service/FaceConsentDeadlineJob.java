package com.ventourkids.features.authorization.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Periodically materializes FACE_ATTENDANCE declines for students past the consent package deadline.
 */
@Component
public class FaceConsentDeadlineJob {

    private final FaceConsentDeadlineService faceConsentDeadlineService;

    public FaceConsentDeadlineJob(FaceConsentDeadlineService faceConsentDeadlineService) {
        this.faceConsentDeadlineService = faceConsentDeadlineService;
    }

    @Scheduled(cron = "${app.face-consent.deadline-decline-cron:0 */15 * * * *}")
    public void declineOverdueFaceConsents() {
        faceConsentDeadlineService.autoDeclineOverdueFaceConsents();
    }
}
