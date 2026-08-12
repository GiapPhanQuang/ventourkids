package com.ventourkids.features.retention.service;

import com.ventourkids.features.identity.service.AuditEventService;
import com.ventourkids.features.retention.entity.RetentionCategory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Audits retention windows when an operation plan becomes COMPLETED.
 * Actual purge is driven by {@link PostTourRetentionJob} querying COMPLETED plans + policy.
 */
@Service
public class TourDataRetentionSchedulingService {

    private static final Logger log = LoggerFactory.getLogger(TourDataRetentionSchedulingService.class);

    private static final EnumSet<RetentionCategory> AUDITED_ON_COMPLETED = EnumSet.of(
            RetentionCategory.FACE_ENROLLMENT,
            RetentionCategory.MEDIA,
            RetentionCategory.LOCATION_TELEMETRY,
            RetentionCategory.LIVESTREAM_RECORDINGS);

    private final RetentionPolicyResolver policyResolver;
    private final AuditEventService auditEventService;

    public TourDataRetentionSchedulingService(
            RetentionPolicyResolver policyResolver,
            AuditEventService auditEventService) {
        this.policyResolver = policyResolver;
        this.auditEventService = auditEventService;
    }

    @Transactional
    public void scheduleOnTourCompleted(UUID operationPlanId, UUID actorAccountId, Instant completedAt) {
        Instant base = completedAt == null ? Instant.now() : completedAt;
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("operationPlanId", operationPlanId.toString());
        payload.put("completedAt", base.toString());

        List<Map<String, String>> windows = AUDITED_ON_COMPLETED.stream()
                .map(category -> {
                    RetentionPolicyResolver.RetentionWindow window = policyResolver.resolve(category);
                    return Map.of(
                            "category", category.name(),
                            "expiresAt", base.plus(window.duration()).toString(),
                            "action", window.action().name());
                })
                .toList();
        payload.put("windows", windows);

        auditEventService.write(
                "DATA_RETENTION",
                "TOUR_DATA_RETENTION_SCHEDULED",
                actorAccountId,
                operationPlanId,
                "OPERATION_PLAN",
                "Post-tour retention windows recorded (jobs purge via COMPLETED + policy)",
                payload);

        log.info("Recorded {} post-tour retention windows for plan {}", windows.size(), operationPlanId);
    }
}
