package com.ventourkids.features.parent.service;

import com.ventourkids.features.parent.repository.ParentInvitationRepository;
import com.ventourkids.features.parent.repository.TripFieldGrantRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Marks overdue PENDING invitations and ACTIVE trip field grants as EXPIRED.
 *
 * <p>Also complements plan-status expiry (COMPLETED/CANCELLED) handled in
 * {@code OperationPlanStateMachineImpl}.</p>
 */
@Component
public class InvitationExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(InvitationExpiryJob.class);

    private final ParentInvitationRepository invitationRepository;
    private final TripFieldGrantRepository grantRepository;

    public InvitationExpiryJob(
            ParentInvitationRepository invitationRepository,
            TripFieldGrantRepository grantRepository) {
        this.invitationRepository = invitationRepository;
        this.grantRepository = grantRepository;
    }

    /** Every hour at minute 15. */
    @Scheduled(cron = "${app.parent-invitation.expiry-cron:0 15 * * * *}")
    @Transactional
    public void expireOverdue() {
        Instant now = Instant.now();
        int invitations = invitationRepository.expireAllPendingPastDue(now);
        int grants = grantRepository.expireAllPastDue(now);
        if (invitations > 0 || grants > 0) {
            log.info("Invitation expiry job: expired {} invitations, {} field grants", invitations, grants);
        } else {
            log.debug("Invitation expiry job: nothing to expire");
        }
    }
}
