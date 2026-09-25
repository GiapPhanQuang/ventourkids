package com.ventourkids.management.operationplan.service;

import com.ventourkids.management.operationplan.entity.OperationCheckpoint;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.repository.OperationCheckpointRepository;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Comparator;
import java.util.UUID;

/**
 * Moves a READY plan to IN_PROGRESS when the school pickup checkpoint time has arrived.
 */
@Service
public class OperationPlanPickupAutoStartService {

    private static final Logger log = LoggerFactory.getLogger(OperationPlanPickupAutoStartService.class);
    private static final String REASON = "Auto-start: den gio moc don hoc sinh tai truong";

    private final OperationPlanRepository operationPlanRepository;
    private final OperationCheckpointRepository operationCheckpointRepository;
    private final OperationPlanStateMachine stateMachine;

    public OperationPlanPickupAutoStartService(
            OperationPlanRepository operationPlanRepository,
            OperationCheckpointRepository operationCheckpointRepository,
            OperationPlanStateMachine stateMachine) {
        this.operationPlanRepository = operationPlanRepository;
        this.operationCheckpointRepository = operationCheckpointRepository;
        this.stateMachine = stateMachine;
    }

    @Transactional
    public boolean startIfPickupTimeReached(UUID planId, Instant now) {
        OperationPlan plan = operationPlanRepository.findById(planId).orElse(null);
        if (plan == null || plan.getStatus() != OperationPlanStatus.READY) {
            return false;
        }
        Instant pickupStart = earliestPickupStart(planId);
        if (pickupStart == null || pickupStart.isAfter(now)) {
            return false;
        }
        stateMachine.transition(plan, OperationPlanTransitionEvent.START, null, REASON);
        operationPlanRepository.save(plan);
        log.info("Auto-started operation plan {} at pickup time {}", planId, pickupStart);
        return true;
    }

    private Instant earliestPickupStart(UUID planId) {
        return operationCheckpointRepository.findByOperationPlanIdOrderBySortOrderAsc(planId).stream()
                .filter(checkpoint -> checkpoint.getKind() != null
                        && "PICKUP".equalsIgnoreCase(checkpoint.getKind()))
                .min(Comparator.comparingInt(OperationCheckpoint::getSortOrder))
                .map(OperationCheckpoint::getPlannedStart)
                .orElse(null);
    }
}
