package com.ventourkids.features.tracking.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class GpsSignalWatchServiceTest {

    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private TrackingAlertService trackingAlertService;

    private GpsSignalWatchService service;

    @BeforeEach
    void setUp() {
        service = new GpsSignalWatchService(jdbcTemplate, trackingAlertService);
    }

    @Test
    void liveFixResolvesLostAlert() {
        UUID planId = UUID.randomUUID();
        UUID guideId = UUID.randomUUID();
        Instant now = Instant.parse("2026-08-26T12:00:00Z");
        service.apply(new GpsSignalWatchService.GuideFixRow(
                planId, guideId, now.minusSeconds(40), now.minusSeconds(600)), now);

        verify(trackingAlertService).resolveOpen(
                planId, guideId, TrackingAlertService.TYPE_GPS_SIGNAL_LOST, "Tín hiệu GPS điện thoại HDV đã trở lại");
        verify(trackingAlertService, never()).raiseOrRefresh(any(), any(), any(), any(), any(), any());
    }

    @Test
    void missedTwoHeartbeatsRaisesLost() {
        UUID planId = UUID.randomUUID();
        UUID guideId = UUID.randomUUID();
        Instant now = Instant.parse("2026-08-26T12:00:00Z");
        service.apply(new GpsSignalWatchService.GuideFixRow(
                planId, guideId, now.minusSeconds(91), now.minusSeconds(600)), now);

        verify(trackingAlertService).raiseOrRefresh(
                eq(planId),
                eq(guideId),
                eq(TrackingAlertService.TYPE_GPS_SIGNAL_LOST),
                eq("WARNING"),
                eq("Mất tín hiệu GPS điện thoại HDV"),
                eq("Không nhận vị trí mới từ điện thoại HDV trong hơn 90 giây."));
    }

    @Test
    void startupGraceSkipsWhenNeverHadAFix() {
        UUID planId = UUID.randomUUID();
        UUID guideId = UUID.randomUUID();
        Instant now = Instant.parse("2026-08-26T12:00:00Z");
        service.apply(new GpsSignalWatchService.GuideFixRow(
                planId, guideId, null, now.minusSeconds(30)), now);

        verify(trackingAlertService, never()).raiseOrRefresh(any(), any(), any(), any(), any(), any());
        verify(trackingAlertService, never()).resolveOpen(any(), any(), any(), any());
    }

    @Test
    void neverHadAFixAfterGraceRaisesLost() {
        UUID planId = UUID.randomUUID();
        UUID guideId = UUID.randomUUID();
        Instant now = Instant.parse("2026-08-26T12:00:00Z");
        service.apply(new GpsSignalWatchService.GuideFixRow(
                planId, guideId, null, now.minusSeconds(91)), now);

        verify(trackingAlertService).raiseOrRefresh(
                eq(planId),
                eq(guideId),
                eq(TrackingAlertService.TYPE_GPS_SIGNAL_LOST),
                eq("WARNING"),
                eq("Mất tín hiệu GPS điện thoại HDV"),
                eq("Chuyến đang chạy nhưng điện thoại HDV chưa gửi vị trí."));
    }
}
