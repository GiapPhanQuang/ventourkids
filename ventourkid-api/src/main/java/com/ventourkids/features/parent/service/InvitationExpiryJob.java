package com.ventourkids.features.parent.service;

import com.ventourkids.features.parent.repository.ParentInvitationRepository;
import com.ventourkids.features.parent.repository.TripFieldGrantRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

/**
 * Marks overdue PENDING invitations, ACTIVE trip field grants, and ACTIVE TRIP parent_links as EXPIRED.
 *
 * <p>Also complements plan-status expiry (COMPLETED/CANCELLED) handled in
 * {@code OperationPlanStateMachineImpl}.</p>
 */
@Component
public class InvitationExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(InvitationExpiryJob.class);

    private final ParentInvitationRepository invitationRepository;
    private final TripFieldGrantRepository grantRepository;
    private final JdbcTemplate jdbcTemplate;

    public InvitationExpiryJob(
            ParentInvitationRepository invitationRepository,
            TripFieldGrantRepository grantRepository,
            JdbcTemplate jdbcTemplate) {
        this.invitationRepository = invitationRepository;
        this.grantRepository = grantRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    /** Every hour at minute 15. */
    @Scheduled(cron = "${app.parent-invitation.expiry-cron:0 15 * * * *}")
    @Transactional
    public void expireOverdue() {
        expireOverdueWithStats();
    }

    /** Manual / scheduled entry with counts for Dev tools. */
    @Transactional
    public ExpiryRunResult expireOverdueWithStats() {
        Instant now = Instant.now();
        int invitations = invitationRepository.expireAllPendingPastDue(now);
        int grants = grantRepository.expireAllPastDue(now);
        int normalizedTripLinks = jdbcTemplate.update("""
                UPDATE parent_links pl
                SET expires_at = GREATEST(
                        pl.created_at + INTERVAL '7 days',
                        ((b.desired_tour_date + 7)::timestamp AT TIME ZONE 'Asia/Ho_Chi_Minh')
                    ),
                    updated_at = now()
                FROM operation_plans op
                JOIN bookings b ON b.id = op.booking_id
                WHERE pl.operation_plan_id = op.id
                  AND pl.link_type = 'TRIP'
                  AND pl.status = 'ACTIVE'
                  AND op.status NOT IN ('COMPLETED', 'CANCELLED')
                  AND pl.expires_at IS NOT NULL
                  AND pl.expires_at < GREATEST(
                        pl.created_at + INTERVAL '7 days',
                        ((b.desired_tour_date + 7)::timestamp AT TIME ZONE 'Asia/Ho_Chi_Minh')
                    )
                """);
        int tripLinks = jdbcTemplate.update("""
                UPDATE parent_links
                SET status = 'EXPIRED',
                    updated_at = now()
                WHERE link_type = 'TRIP'
                  AND status = 'ACTIVE'
                  AND expires_at IS NOT NULL
                  AND expires_at < ?
                """, Timestamp.from(now));
        if (invitations > 0 || grants > 0 || normalizedTripLinks > 0 || tripLinks > 0) {
            log.info("Invitation expiry job: expired {} invitations, {} field grants, {} trip links; normalized {} trip links",
                    invitations, grants, tripLinks, normalizedTripLinks);
        } else {
            log.debug("Invitation expiry job: nothing to expire");
        }
        return new ExpiryRunResult(invitations, grants, tripLinks);
    }

    /** Dev tools: expire ACTIVE TRIP links for one operation plan (force). */
    @Transactional
    public ExpiryRunResult expireTripLinksForPlan(UUID operationPlanId) {
        int tripLinks = jdbcTemplate.update("""
                UPDATE parent_links
                SET status = 'EXPIRED',
                    updated_at = now()
                WHERE link_type = 'TRIP'
                  AND status = 'ACTIVE'
                  AND operation_plan_id = ?
                """, operationPlanId);
        if (tripLinks > 0) {
            log.info("Expired {} trip links for plan {}", tripLinks, operationPlanId);
        }
        return new ExpiryRunResult(0, 0, tripLinks);
    }

    public record ExpiryRunResult(int invitations, int fieldGrants, int tripLinks) {
        public int total() {
            return invitations + fieldGrants + tripLinks;
        }
    }
}
