package com.ventourkids.management.operationplan.service;

import com.ventourkids.management.operationplan.entity.OperationCheckpoint;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.repository.OperationCheckpointRepository;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OperationPlanPickupAutoStartServiceTest {

    @Mock
    private OperationPlanRepository operationPlanRepository;
    @Mock
    private OperationCheckpointRepository operationCheckpointRepository;
    @Mock
    private OperationPlanStateMachine stateMachine;

    @Test
    void startsReadyPlanWhenPickupTimeHasArrived() {
        UUID planId = UUID.randomUUID();
        Instant now = Instant.parse("2026-09-25T00:00:00Z");
        OperationPlan plan = readyPlan(planId);
        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(operationCheckpointRepository.findByOperationPlanIdOrderBySortOrderAsc(planId))
                .thenReturn(List.of(pickup(planId, 0, now.minusSeconds(60))));

        boolean started = service().startIfPickupTimeReached(planId, now);

        assertThat(started).isTrue();
        verify(stateMachine).transition(plan, OperationPlanTransitionEvent.START, null,
                "Auto-start: den gio moc don hoc sinh tai truong");
        verify(operationPlanRepository).save(plan);
    }

    @Test
    void doesNotStartBeforePickupTime() {
        UUID planId = UUID.randomUUID();
        Instant now = Instant.parse("2026-09-25T00:00:00Z");
        OperationPlan plan = readyPlan(planId);
        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(operationCheckpointRepository.findByOperationPlanIdOrderBySortOrderAsc(planId))
                .thenReturn(List.of(pickup(planId, 0, now.plusSeconds(60))));

        boolean started = service().startIfPickupTimeReached(planId, now);

        assertThat(started).isFalse();
        verify(stateMachine, never()).transition(
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void usesEarliestPickupAndSkipsPlansThatAreNotReady() {
        UUID planId = UUID.randomUUID();
        Instant now = Instant.parse("2026-09-25T00:00:00Z");
        OperationPlan plan = readyPlan(planId);
        plan.setStatus(OperationPlanStatus.IN_PROGRESS);
        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan));

        boolean started = service().startIfPickupTimeReached(planId, now);

        assertThat(started).isFalse();
        verify(operationCheckpointRepository, never()).findByOperationPlanIdOrderBySortOrderAsc(planId);
    }

    private OperationPlanPickupAutoStartService service() {
        return new OperationPlanPickupAutoStartService(
                operationPlanRepository, operationCheckpointRepository, stateMachine);
    }

    private static OperationPlan readyPlan(UUID planId) {
        OperationPlan plan = new OperationPlan();
        plan.setId(planId);
        plan.setStatus(OperationPlanStatus.READY);
        return plan;
    }

    private static OperationCheckpoint pickup(UUID planId, int sortOrder, Instant plannedStart) {
        OperationCheckpoint checkpoint = new OperationCheckpoint();
        checkpoint.setId(UUID.randomUUID());
        checkpoint.setOperationPlanId(planId);
        checkpoint.setKind("PICKUP");
        checkpoint.setSortOrder(sortOrder);
        checkpoint.setPlannedStart(plannedStart);
        checkpoint.setName("Đón học sinh tại trường");
        return checkpoint;
    }
}
