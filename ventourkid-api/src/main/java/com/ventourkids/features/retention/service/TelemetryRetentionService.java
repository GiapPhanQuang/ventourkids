package com.ventourkids.features.retention.service;

import com.ventourkids.features.tracking.repository.OperationCheckpointEventRepository;
import com.ventourkids.features.tracking.repository.TelemetryEventRepository;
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
    private final TelemetryEventRepository telemetryEventRepository;
    private final OperationCheckpointEventRepository checkpointEventRepository;

    public TelemetryRetentionService(
            RetentionLegalHoldService legalHoldService,
            TelemetryEventRepository telemetryEventRepository,
            OperationCheckpointEventRepository checkpointEventRepository) {
        this.legalHoldService = legalHoldService;
        this.telemetryEventRepository = telemetryEventRepository;
        this.checkpointEventRepository = checkpointEventRepository;
    }

    @Transactional
    public int purgeByOperationPlan(UUID planId) {
        if (legalHoldService.hasOpenIncident(planId)) {
            log.info("Skipping telemetry purge for plan {} due to OPEN incident legal hold", planId);
            return 0;
        }

        checkpointEventRepository.detachTelemetryByOperationPlanId(planId);
        int deleted = (int) telemetryEventRepository.deleteByOperationPlanId(planId);
        log.info("Purged {} telemetry events for plan {}", deleted, planId);
        return deleted;
    }
}
