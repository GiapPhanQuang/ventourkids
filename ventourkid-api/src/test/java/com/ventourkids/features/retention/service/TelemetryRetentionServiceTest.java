package com.ventourkids.features.retention.service;

import com.ventourkids.features.tracking.repository.OperationCheckpointEventRepository;
import com.ventourkids.features.tracking.repository.TelemetryEventRepository;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TelemetryRetentionServiceTest {

    @Test
    void purgeByOperationPlan_detachesCheckpointEventsBeforeDelete() {
        UUID planId = UUID.randomUUID();
        RetentionLegalHoldService legalHoldService = mock(RetentionLegalHoldService.class);
        TelemetryEventRepository telemetryEventRepository = mock(TelemetryEventRepository.class);
        OperationCheckpointEventRepository checkpointEventRepository = mock(OperationCheckpointEventRepository.class);
        when(legalHoldService.hasOpenIncident(planId)).thenReturn(false);
        when(telemetryEventRepository.deleteByOperationPlanId(planId)).thenReturn(4L);

        TelemetryRetentionService service = new TelemetryRetentionService(
                legalHoldService, telemetryEventRepository, checkpointEventRepository);

        assertThat(service.purgeByOperationPlan(planId)).isEqualTo(4);

        InOrder order = inOrder(checkpointEventRepository, telemetryEventRepository);
        order.verify(checkpointEventRepository).detachTelemetryByOperationPlanId(planId);
        order.verify(telemetryEventRepository).deleteByOperationPlanId(planId);
    }

    @Test
    void purgeByOperationPlan_skipsWhenLegalHold() {
        UUID planId = UUID.randomUUID();
        RetentionLegalHoldService legalHoldService = mock(RetentionLegalHoldService.class);
        TelemetryEventRepository telemetryEventRepository = mock(TelemetryEventRepository.class);
        OperationCheckpointEventRepository checkpointEventRepository = mock(OperationCheckpointEventRepository.class);
        when(legalHoldService.hasOpenIncident(planId)).thenReturn(true);

        TelemetryRetentionService service = new TelemetryRetentionService(
                legalHoldService, telemetryEventRepository, checkpointEventRepository);

        assertThat(service.purgeByOperationPlan(planId)).isZero();
        verify(checkpointEventRepository, never()).detachTelemetryByOperationPlanId(planId);
        verify(telemetryEventRepository, never()).deleteByOperationPlanId(planId);
    }
}
