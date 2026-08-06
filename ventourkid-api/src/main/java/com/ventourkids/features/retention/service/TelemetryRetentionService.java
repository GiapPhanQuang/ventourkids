package com.ventourkids.features.retention.service;

import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.repository.TelemetryEventRepository;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Hard-deletes telemetry_events for assignments belonging to a completed plan.
 */
@Service
public class TelemetryRetentionService {

    private static final Logger log = LoggerFactory.getLogger(TelemetryRetentionService.class);

    private final RetentionLegalHoldService legalHoldService;
    private final TrackerAssignmentRepository trackerAssignmentRepository;
    private final TelemetryEventRepository telemetryEventRepository;

    public TelemetryRetentionService(
            RetentionLegalHoldService legalHoldService,
            TrackerAssignmentRepository trackerAssignmentRepository,
            TelemetryEventRepository telemetryEventRepository) {
        this.legalHoldService = legalHoldService;
        this.trackerAssignmentRepository = trackerAssignmentRepository;
        this.telemetryEventRepository = telemetryEventRepository;
    }

    @Transactional
    public int purgeByOperationPlan(UUID planId) {
        if (legalHoldService.hasOpenIncident(planId)) {
            log.info("Skipping telemetry purge for plan {} due to OPEN incident legal hold", planId);
            return 0;
        }

        List<TrackerAssignment> assignments = trackerAssignmentRepository.findByOperationPlanId(planId);
        int deleted = 0;
        for (TrackerAssignment assignment : assignments) {
            deleted += telemetryEventRepository.deleteByAssignmentId(assignment.getId());
        }
        if (deleted > 0) {
            log.info("Telemetry retention deleted {} events for plan {}", deleted, planId);
        }
        return deleted;
    }
}
