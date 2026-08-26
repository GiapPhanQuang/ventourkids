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

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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
        when(trackingAlertRepository.save(any(TrackingAlert.class))).thenAnswer(invocation -> {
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
        when(trackingAlertRepository.findByOperationPlanIdAndDedupeKeyAndStatus(
                eq(planId), eq("GPS_SIGNAL_LOST:" + guideId), eq("OPEN")))
                .thenReturn(Optional.empty());

        TrackingAlert saved = service.raiseOrRefresh(
                planId, guideId, TrackingAlertService.TYPE_GPS_SIGNAL_LOST,
                "WARNING", "Mất tín hiệu GPS", "Hơn 90 giây");

        assertEquals("OPEN", saved.getStatus());
        assertEquals("GPS_SIGNAL_LOST:" + guideId, saved.getDedupeKey());
        verify(eventPublisher).publishEvent(any(TrackingAlertRaisedEvent.class));
        verify(trackingSseService).publishEvent(eq(planId), eq("alert.updated"), any());
    }

    @Test
    void raiseOrRefreshDoesNotReNotifyWhenAlreadyOpen() {
        UUID planId = UUID.randomUUID();
        UUID guideId = UUID.randomUUID();
        TrackingAlert existing = TrackingAlert.builder()
                .id(UUID.randomUUID())
                .operationPlanId(planId)
                .tourGuideId(guideId)
                .alertType(TrackingAlertService.TYPE_GPS_GAP_OVERRIDE)
                .severity("WARNING")
                .status("OPEN")
                .dedupeKey("GPS_GAP_OVERRIDE:" + guideId)
                .title("old")
                .message("old")
                .firstOccurredAt(Instant.parse("2026-08-26T10:00:00Z"))
                .lastOccurredAt(Instant.parse("2026-08-26T10:00:00Z"))
                .build();
        when(trackingAlertRepository.findByOperationPlanIdAndDedupeKeyAndStatus(
                eq(planId), eq("GPS_GAP_OVERRIDE:" + guideId), eq("OPEN")))
                .thenReturn(Optional.of(existing));

        TrackingAlert saved = service.raiseOrRefresh(
                planId, guideId, TrackingAlertService.TYPE_GPS_GAP_OVERRIDE,
                "WARNING", "HDV thao tác khi chưa có vị trí GPS", "Trong nhà");

        assertEquals("Trong nhà", saved.getMessage());
        verify(eventPublisher, never()).publishEvent(any());
        verify(trackingSseService).publishEvent(eq(planId), eq("alert.updated"), any());
    }

    @Test
    void resolveOpenMarksAlertResolved() {
        UUID planId = UUID.randomUUID();
        UUID guideId = UUID.randomUUID();
        TrackingAlert existing = TrackingAlert.builder()
                .id(UUID.randomUUID())
                .operationPlanId(planId)
                .tourGuideId(guideId)
                .alertType(TrackingAlertService.TYPE_GPS_SIGNAL_LOST)
                .severity("WARNING")
                .status("OPEN")
                .dedupeKey("GPS_SIGNAL_LOST:" + guideId)
                .title("lost")
                .message("lost")
                .firstOccurredAt(Instant.now())
                .lastOccurredAt(Instant.now())
                .build();
        when(trackingAlertRepository.findByOperationPlanIdAndDedupeKeyAndStatus(
                eq(planId), eq("GPS_SIGNAL_LOST:" + guideId), eq("OPEN")))
                .thenReturn(Optional.of(existing));

        service.resolveOpen(planId, guideId, TrackingAlertService.TYPE_GPS_SIGNAL_LOST, "GPS trở lại");

        ArgumentCaptor<TrackingAlert> captor = ArgumentCaptor.forClass(TrackingAlert.class);
        verify(trackingAlertRepository).save(captor.capture());
        assertEquals("RESOLVED", captor.getValue().getStatus());
        assertEquals("GPS trở lại", captor.getValue().getResolutionNote());
        assertNotNull(captor.getValue().getResolvedAt());
    }
}
