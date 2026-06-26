package com.ventourkids.features.tracking.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

@Service
public class TrackingAuditService {
    private static final Logger LOGGER = LoggerFactory.getLogger(TrackingAuditService.class);

    public void record(UUID actorAccountId, String role, String action, UUID referenceId, String reason, String result) {
        LOGGER.info(
                "tracking_audit actorAccountId={} role={} action={} referenceId={} reasonPresent={} result={} timestamp={}",
                actorAccountId,
                role,
                action,
                referenceId,
                reason != null && !reason.isBlank(),
                result,
                Instant.now());
    }
}
