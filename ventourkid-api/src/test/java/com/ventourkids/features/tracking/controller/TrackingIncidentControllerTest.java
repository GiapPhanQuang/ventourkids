package com.ventourkids.features.tracking.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.tracking.dto.OpsDto.CreateIncidentRequest;
import com.ventourkids.features.tracking.entity.IncidentReport;
import com.ventourkids.features.tracking.service.TrackingAlertService;
import com.ventourkids.features.tracking.service.TrackingIncidentService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TrackingIncidentControllerTest {
    private final TrackingIncidentService trackingIncidentService = mock(TrackingIncidentService.class);
    private final TrackingAlertService trackingAlertService = mock(TrackingAlertService.class);
    private final TrackingIncidentController controller =
            new TrackingIncidentController(trackingIncidentService, trackingAlertService);

    @Test
    void createIncidentForOperationCopiesIdempotencyHeaderWhenBodyOmitsIt() {
        UUID actorId = UUID.randomUUID();
        UUID operationPlanId = UUID.randomUUID();
        String idempotencyKey = UUID.randomUUID().toString();
        CreateIncidentRequest request = CreateIncidentRequest.builder()
                .incidentType("SAFETY")
                .severity("WARNING")
                .title("Delayed bus")
                .incidentTime(Instant.parse("2026-08-02T01:15:00Z"))
                .offlineCreated(true)
                .build();
        IncidentReport report = IncidentReport.builder()
                .id(UUID.randomUUID())
                .operationPlanId(operationPlanId)
                .reporterId(actorId)
                .reporterRole("STAFF")
                .incidentType("SAFETY")
                .severity("WARNING")
                .status("OPEN")
                .title("Delayed bus")
                .incidentTime(request.getIncidentTime())
                .idempotencyKey(idempotencyKey)
                .isOfflineCreated(true)
                .build();
        when(trackingIncidentService.createIncident(eq(request), eq(actorId))).thenReturn(report);

        ApiResponse<IncidentReport> response = controller.createIncidentForOperation(
                operationPlanId,
                request,
                idempotencyKey,
                authentication(actorId));

        ArgumentCaptor<CreateIncidentRequest> captor = ArgumentCaptor.forClass(CreateIncidentRequest.class);
        verify(trackingIncidentService).createIncident(captor.capture(), eq(actorId));
        assertThat(response.data()).isSameAs(report);
        assertThat(captor.getValue().getOperationPlanId()).isEqualTo(operationPlanId);
        assertThat(captor.getValue().getIdempotencyKey()).isEqualTo(idempotencyKey);
        assertThat(captor.getValue().getOfflineCreated()).isTrue();
    }

    private Authentication authentication(UUID actorId) {
        return new UsernamePasswordAuthenticationToken(actorId.toString(), "N/A");
    }
}
