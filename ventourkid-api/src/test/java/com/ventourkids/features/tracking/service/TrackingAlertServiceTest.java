package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.entity.TrackingAlert;
import com.ventourkids.features.tracking.event.TrackingAlertRaisedEvent;
import com.ventourkids.features.tracking.repository.TrackingAlertRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TrackingAlertServiceTest {

    @Mock
    private TrackingAlertRepository trackingAlertRepository;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private TrackingSseService trackingSseService;

    private TrackingAlertService service;

    @BeforeEach
    void setUp() {
        service = new TrackingAlertService(trackingAlertRepository, eventPublisher, trackingSseService);
        // Lenient: race-recovery test overrides save(); strict stubs would fail UnnecessaryStubbing.
        lenient().when(trackingAlertRepository.save(any(TrackingAlert.class))).thenAnswer(invocation -> {
            TrackingAlert alert = invocation.getArgument(0);
            if (alert.getId() == null) {
                alert.setId(UUID.randomUUID());
            }
            return alert;
        });
    }

    @Test
    void raiseOrRefreshCreatesOpenAlertAndNotifiesOnce() {
        UUID planId = UUID.randomUUID();
        UUID guideId = UUID.randomUUID();
        String dedupeKey = TrackingAlertService.dedupeKey(planId, guideId, TrackingAlertService.TYPE_GPS_SIGNAL_LOST);
        when(trackingAlertRepository.findFirstByOperationPlanIdAndDedupeKeyAndStatusIn(
                eq(planId), eq(dedupeKey), eq(List.of("OPEN", "ACKNOWLEDGED"))))
                .thenReturn(Optional.empty());
        when(trackingAlertRepository.findFirstByOperationPlanIdAndDedupeKeyAndStatusIn(
                eq(planId), eq(TrackingAlertService.legacyDedupeKey(guideId, TrackingAlertService.TYPE_GPS_SIGNAL_LOST)),
                eq(List.of("OPEN", "ACKNOWLEDGED"))))
                .thenReturn(Optional.empty());
        when(trackingAlertRepository.findFirstByDedupeKeyAndStatusIn(
                eq(TrackingAlertService.legacyDedupeKey(guideId, TrackingAlertService.TYPE_GPS_SIGNAL_LOST)),
                eq(List.of("OPEN", "ACKNOWLEDGED"))))
                .thenReturn(Optional.empty());

        TrackingAlert saved = service.raiseOrRefresh(
                planId, guideId, TrackingAlertService.TYPE_GPS_SIGNAL_LOST,
                "WARNING", "Mất tín hiệu GPS", "Hơn 90 giây");

        assertEquals("OPEN", saved.getStatus());
        assertEquals(dedupeKey, saved.getDedupeKey());
        verify(eventPublisher).publishEvent(any(TrackingAlertRaisedEvent.class));
        verify(trackingSseService).publishEvent(eq(planId), eq("alert.updated"), any());
    }

    @Test
    void raiseOrRefreshDoesNotReNotifyWhenAlreadyOpen() {
        UUID planId = UUID.randomUUID();
        UUID guideId = UUID.randomUUID();
        String dedupeKey = TrackingAlertService.dedupeKey(planId, guideId, TrackingAlertService.TYPE_GPS_GAP_OVERRIDE);
        TrackingAlert existing = TrackingAlert.builder()
                .id(UUID.randomUUID())
                .operationPlanId(planId)
                .tourGuideId(guideId)
                .alertType(TrackingAlertService.TYPE_GPS_GAP_OVERRIDE)
                .severity("WARNING")
                .status("OPEN")
                .dedupeKey(dedupeKey)
                .title("old")
                .message("old")
                .firstOccurredAt(Instant.parse("2026-08-26T10:00:00Z"))
                .lastOccurredAt(Instant.parse("2026-08-26T10:00:00Z"))
                .build();
        when(trackingAlertRepository.findFirstByOperationPlanIdAndDedupeKeyAndStatusIn(
                eq(planId), eq(dedupeKey), eq(List.of("OPEN", "ACKNOWLEDGED"))))
                .thenReturn(Optional.of(existing));

        TrackingAlert saved = service.raiseOrRefresh(
                planId, guideId, TrackingAlertService.TYPE_GPS_GAP_OVERRIDE,
                "WARNING", "HDV thao tác khi chưa có vị trí GPS", "Trong nhà");

        assertEquals("Trong nhà", saved.getMessage());
        verify(eventPublisher, never()).publishEvent(any());
        verify(trackingSseService).publishEvent(eq(planId), eq("alert.updated"), any());
    }

    @Test
    void raiseOrRefresh_refreshesAcknowledgedLegacyAlertWithoutInsert() {
        UUID planId = UUID.randomUUID();
        UUID guideId = UUID.randomUUID();
        String legacyKey = TrackingAlertService.legacyDedupeKey(guideId, TrackingAlertService.TYPE_GPS_SIGNAL_LOST);
        TrackingAlert acknowledged = TrackingAlert.builder()
                .id(UUID.randomUUID())
                .operationPlanId(planId)
                .tourGuideId(guideId)
                .alertType(TrackingAlertService.TYPE_GPS_SIGNAL_LOST)
                .severity("WARNING")
                .status("ACKNOWLEDGED")
                .dedupeKey(legacyKey)
                .title("lost")
                .message("lost")
                .firstOccurredAt(Instant.parse("2026-08-26T10:00:00Z"))
                .lastOccurredAt(Instant.parse("2026-08-26T10:00:00Z"))
                .build();
        String dedupeKey = TrackingAlertService.dedupeKey(planId, guideId, TrackingAlertService.TYPE_GPS_SIGNAL_LOST);
        when(trackingAlertRepository.findFirstByOperationPlanIdAndDedupeKeyAndStatusIn(
                eq(planId), eq(dedupeKey), eq(List.of("OPEN", "ACKNOWLEDGED"))))
                .thenReturn(Optional.empty());
        when(trackingAlertRepository.findFirstByOperationPlanIdAndDedupeKeyAndStatusIn(
                eq(planId), eq(legacyKey), eq(List.of("OPEN", "ACKNOWLEDGED"))))
                .thenReturn(Optional.of(acknowledged));

        TrackingAlert saved = service.raiseOrRefresh(
                planId, guideId, TrackingAlertService.TYPE_GPS_SIGNAL_LOST,
                "WARNING", "Mất tín hiệu GPS điện thoại HDV", "Hơn 90 giây");

        assertEquals("ACKNOWLEDGED", saved.getStatus());
        assertEquals("Hơn 90 giây", saved.getMessage());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void raiseOrRefresh_recoversFromDuplicateKeyRace() {
        UUID planId = UUID.randomUUID();
        UUID guideId = UUID.randomUUID();
        String dedupeKey = TrackingAlertService.dedupeKey(planId, guideId, TrackingAlertService.TYPE_GPS_SIGNAL_LOST);
        String legacyKey = TrackingAlertService.legacyDedupeKey(guideId, TrackingAlertService.TYPE_GPS_SIGNAL_LOST);
        TrackingAlert existing = TrackingAlert.builder()
                .id(UUID.randomUUID())
                .operationPlanId(planId)
                .tourGuideId(guideId)
                .alertType(TrackingAlertService.TYPE_GPS_SIGNAL_LOST)
                .severity("WARNING")
                .status("OPEN")
                .dedupeKey(legacyKey)
                .title("lost")
                .message("old")
                .firstOccurredAt(Instant.now())
                .lastOccurredAt(Instant.now())
                .build();
        when(trackingAlertRepository.findFirstByOperationPlanIdAndDedupeKeyAndStatusIn(
                eq(planId), eq(dedupeKey), eq(List.of("OPEN", "ACKNOWLEDGED"))))
                .thenReturn(Optional.empty());
        when(trackingAlertRepository.findFirstByOperationPlanIdAndDedupeKeyAndStatusIn(
                eq(planId), eq(legacyKey), eq(List.of("OPEN", "ACKNOWLEDGED"))))
                .thenReturn(Optional.empty(), Optional.of(existing));
        when(trackingAlertRepository.findFirstByDedupeKeyAndStatusIn(
                eq(legacyKey), eq(List.of("OPEN", "ACKNOWLEDGED"))))
                .thenReturn(Optional.empty());
        when(trackingAlertRepository.save(any(TrackingAlert.class)))
                .thenThrow(new DataIntegrityViolationException("uq_open_tracking_alert"))
                .thenAnswer(invocation -> invocation.getArgument(0));

        TrackingAlert saved = service.raiseOrRefresh(
                planId, guideId, TrackingAlertService.TYPE_GPS_SIGNAL_LOST,
                "WARNING", "Mất tín hiệu GPS điện thoại HDV", "Hơn 90 giây");

        assertEquals("Hơn 90 giây", saved.getMessage());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void resolveOpenMarksAlertResolved() {
        UUID planId = UUID.randomUUID();
        UUID guideId = UUID.randomUUID();
        String dedupeKey = TrackingAlertService.dedupeKey(planId, guideId, TrackingAlertService.TYPE_GPS_SIGNAL_LOST);
        TrackingAlert existing = TrackingAlert.builder()
                .id(UUID.randomUUID())
                .operationPlanId(planId)
                .tourGuideId(guideId)
                .alertType(TrackingAlertService.TYPE_GPS_SIGNAL_LOST)
                .severity("WARNING")
                .status("OPEN")
                .dedupeKey(dedupeKey)
                .title("lost")
                .message("lost")
                .firstOccurredAt(Instant.now())
                .lastOccurredAt(Instant.now())
                .build();
        when(trackingAlertRepository.findFirstByOperationPlanIdAndDedupeKeyAndStatusIn(
                eq(planId), eq(dedupeKey), eq(List.of("OPEN", "ACKNOWLEDGED"))))
                .thenReturn(Optional.of(existing));

        service.resolveOpen(planId, guideId, TrackingAlertService.TYPE_GPS_SIGNAL_LOST, "GPS trở lại");

        ArgumentCaptor<TrackingAlert> captor = ArgumentCaptor.forClass(TrackingAlert.class);
        verify(trackingAlertRepository).save(captor.capture());
        assertEquals("RESOLVED", captor.getValue().getStatus());
        assertEquals("GPS trở lại", captor.getValue().getResolutionNote());
        assertNotNull(captor.getValue().getResolvedAt());
    }

    @Test
    void raiseOrRefresh_reopensRecentlyResolvedGpsLostWithoutNotify() {
        UUID planId = UUID.randomUUID();
        UUID guideId = UUID.randomUUID();
        String dedupeKey = TrackingAlertService.dedupeKey(planId, guideId, TrackingAlertService.TYPE_GPS_SIGNAL_LOST);
        TrackingAlert resolved = TrackingAlert.builder()
                .id(UUID.randomUUID())
                .operationPlanId(planId)
                .tourGuideId(guideId)
                .alertType(TrackingAlertService.TYPE_GPS_SIGNAL_LOST)
                .severity("WARNING")
                .status("RESOLVED")
                .dedupeKey(dedupeKey)
                .title("lost")
                .message("old")
                .firstOccurredAt(Instant.now().minusSeconds(120))
                .lastOccurredAt(Instant.now().minusSeconds(60))
                .resolvedAt(Instant.now().minusSeconds(30))
                .build();
        when(trackingAlertRepository.findFirstByOperationPlanIdAndDedupeKeyAndStatusIn(
                eq(planId), eq(dedupeKey), eq(List.of("OPEN", "ACKNOWLEDGED"))))
                .thenReturn(Optional.empty());
        when(trackingAlertRepository.findFirstByOperationPlanIdAndDedupeKeyAndStatusIn(
                eq(planId), eq(TrackingAlertService.legacyDedupeKey(guideId, TrackingAlertService.TYPE_GPS_SIGNAL_LOST)),
                eq(List.of("OPEN", "ACKNOWLEDGED"))))
                .thenReturn(Optional.empty());
        when(trackingAlertRepository.findFirstByDedupeKeyAndStatusIn(
                eq(TrackingAlertService.legacyDedupeKey(guideId, TrackingAlertService.TYPE_GPS_SIGNAL_LOST)),
                eq(List.of("OPEN", "ACKNOWLEDGED"))))
                .thenReturn(Optional.empty());
        when(trackingAlertRepository.findFirstByOperationPlanIdAndDedupeKeyOrderByLastOccurredAtDesc(
                planId, dedupeKey))
                .thenReturn(Optional.of(resolved));

        TrackingAlert saved = service.raiseOrRefresh(
                planId, guideId, TrackingAlertService.TYPE_GPS_SIGNAL_LOST,
                "WARNING", "Mất tín hiệu GPS điện thoại HDV", "Hơn 90 giây");

        assertEquals("OPEN", saved.getStatus());
        assertEquals("Hơn 90 giây", saved.getMessage());
        verify(eventPublisher, never()).publishEvent(any());
        verify(trackingSseService).publishEvent(eq(planId), eq("alert.updated"), any());
    }
}
