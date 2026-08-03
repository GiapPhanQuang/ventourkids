package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.dto.OpsDto.AcknowledgeAlertRequest;
import com.ventourkids.features.tracking.dto.OpsDto.ResolveAlertRequest;
import com.ventourkids.features.tracking.entity.TrackingAlert;
import com.ventourkids.features.tracking.repository.TrackingAlertRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link TrackingAlertService} — mã TC: ALERT (xem tracking_TDD_implementation_plan §B).
 */
class TrackingAlertServiceTest {

    private static final UUID PLAN = UUID.randomUUID();
    private static final UUID ACTOR = UUID.randomUUID();

    private TrackingAlertRepository repository;
    private ApplicationEventPublisher eventPublisher;
    private TrackingAlertService service;

    @BeforeEach
    void setUp() {
        repository = mock(TrackingAlertRepository.class);
        eventPublisher = mock(ApplicationEventPublisher.class);
        service = new TrackingAlertService(repository, eventPublisher);
        when(repository.save(any(TrackingAlert.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
        // ALERT-TC-001 — getAlertsByPlan có status → lọc theo status
    void getAlertsByPlanFiltersByStatusWhenProvided() {
        service.getAlertsByPlan(PLAN, "OPEN");
        verify(repository).findByOperationPlanIdAndStatus(PLAN, "OPEN");
    }

    @Test
        // ALERT-TC-001b — getAlertsByPlan không status → lấy tất cả
    void getAlertsByPlanReturnsAllWhenNoStatus() {
        service.getAlertsByPlan(PLAN, null);
        verify(repository).findByOperationPlanId(PLAN);
    }

    @Test
        // ALERT-TC-ack-notfound — acknowledge alert không tồn tại → IllegalArgumentException
    void acknowledgeThrowsWhenAlertMissing() {
        UUID alertId = UUID.randomUUID();
        when(repository.findById(alertId)).thenReturn(Optional.empty());
        AcknowledgeAlertRequest req = AcknowledgeAlertRequest.builder().alertId(alertId).note("seen").build();

        assertThrows(IllegalArgumentException.class, () -> service.acknowledgeAlert(req, ACTOR));
    }

    @Test
        // ALERT-TC-ack — acknowledge → status ACKNOWLEDGED + actor
    void acknowledgeSetsStatusAndActor() {
        UUID alertId = UUID.randomUUID();
        TrackingAlert alert = TrackingAlert.builder().operationPlanId(PLAN).status("OPEN").build();
        when(repository.findById(alertId)).thenReturn(Optional.of(alert));
        AcknowledgeAlertRequest req = AcknowledgeAlertRequest.builder().alertId(alertId).note("seen").build();

        TrackingAlert result = service.acknowledgeAlert(req, ACTOR);

        assertEquals("ACKNOWLEDGED", result.getStatus());
        assertEquals(ACTOR, result.getAcknowledgedByAccountId());
    }

    @Test
        // ALERT-TC-resolve — resolve → status RESOLVED + note
    void resolveSetsStatusAndNote() {
        UUID alertId = UUID.randomUUID();
        TrackingAlert alert = TrackingAlert.builder().operationPlanId(PLAN).status("ACKNOWLEDGED").build();
        when(repository.findById(alertId)).thenReturn(Optional.of(alert));
        ResolveAlertRequest req = ResolveAlertRequest.builder().alertId(alertId).resolutionNote("done").build();

        TrackingAlert result = service.resolveAlert(req, ACTOR);

        assertEquals("RESOLVED", result.getStatus());
        assertEquals("done", result.getResolutionNote());
        assertEquals(ACTOR, result.getResolvedByAccountId());
    }

    @Test
        // ALERT-TC-sos-new — raiseSos khi chưa có OPEN → tạo alert SOS status OPEN
    void raiseSosCreatesNewOpenAlert() {
        when(repository.findByOperationPlanIdAndDedupeKeyAndStatus(eq(PLAN), any(), eq("OPEN")))
                .thenReturn(Optional.empty());

        service.raiseSos(PLAN, null, "help", ACTOR);

        ArgumentCaptor<TrackingAlert> captor = ArgumentCaptor.forClass(TrackingAlert.class);
        verify(repository).save(captor.capture());
        assertEquals("OPEN", captor.getValue().getStatus());
        assertEquals("SOS", captor.getValue().getAlertType());
    }

    @Test
        // ALERT-TC-sos-dedupe — raiseSos khi đã có OPEN → cập nhật, không tạo mới
    void raiseSosUpdatesExistingOpenAlert() {
        TrackingAlert existing = TrackingAlert.builder().operationPlanId(PLAN).alertType("SOS").status("OPEN").build();
        when(repository.findByOperationPlanIdAndDedupeKeyAndStatus(eq(PLAN), any(), eq("OPEN")))
                .thenReturn(Optional.of(existing));

        TrackingAlert result = service.raiseSos(PLAN, null, "updated", ACTOR);

        assertEquals("updated", result.getMessage());
        assertEquals("OPEN", result.getStatus());
    }
}
