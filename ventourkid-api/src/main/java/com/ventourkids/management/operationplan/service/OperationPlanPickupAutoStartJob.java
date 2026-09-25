package com.ventourkids.management.operationplan.service;

import com.ventourkids.management.operationplan.repository.OperationCheckpointRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

/**
 * Starts READY tours when the school pickup checkpoint ({@code PICKUP}, "Đón học sinh tại trường")
 * reaches {@code planned_start}. Checked once a minute.
 */
@Component
public class OperationPlanPickupAutoStartJob {

    private static final Logger log = LoggerFactory.getLogger(OperationPlanPickupAutoStartJob.class);

    private final OperationCheckpointRepository operationCheckpointRepository;
    private final OperationPlanPickupAutoStartService autoStartService;

    public OperationPlanPickupAutoStartJob(
            OperationCheckpointRepository operationCheckpointRepository,
            OperationPlanPickupAutoStartService autoStartService) {
        this.operationCheckpointRepository = operationCheckpointRepository;
        this.autoStartService = autoStartService;
    }

    @Scheduled(cron = "${ventourkids.operation-plan.pickup-autostart-cron:0 * * * * *}")
    public void startDuePlans() {
        Instant now = Instant.now();
        for (UUID planId : operationCheckpointRepository.findReadyPlanIdsAtPickupTime(now)) {
            try {
                autoStartService.startIfPickupTimeReached(planId, now);
            } catch (RuntimeException exception) {
                log.warn("Auto-start skipped for operation plan {}: {}", planId, exception.getMessage());
            }
        }
    }
}
