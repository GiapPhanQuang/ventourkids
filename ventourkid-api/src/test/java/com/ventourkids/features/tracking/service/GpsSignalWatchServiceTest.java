package com.ventourkids.features.tracking.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
    void liveFixResolvesLostAlertWithGuideAndVehicle() {
        UUID planId = UUID.randomUUID();
        UUID guideId = UUID.randomUUID();
        Instant now = Instant.parse("2026-08-26T12:00:00Z");
        service.apply(new GpsSignalWatchService.GuideFixRow(
                planId, guideId, "Nguyễn Văn A", "51B-123.45",
                now.minusSeconds(40), now.minusSeconds(600)), now);

        verify(trackingAlertService).resolveOpen(
                planId,
                guideId,
                TrackingAlertService.TYPE_GPS_SIGNAL_LOST,
                "Tín hiệu GPS điện thoại HDV Nguyễn Văn A (51B-123.45) đã trở lại");
        verify(trackingAlertService, never()).raiseOrRefresh(any(), any(), any(), any(), any(), any());
    }

    @Test
    void missedTwoHeartbeatsRaisesLostWithGuideAndVehicle() {
        UUID planId = UUID.randomUUID();
        UUID guideId = UUID.randomUUID();
        Instant now = Instant.parse("2026-08-26T12:00:00Z");
        service.apply(new GpsSignalWatchService.GuideFixRow(
                planId, guideId, "Nguyễn Văn A", "51B-123.45",
                now.minusSeconds(91), now.minusSeconds(600)), now);

        verify(trackingAlertService).raiseOrRefresh(
                eq(planId),
                eq(guideId),
                eq(TrackingAlertService.TYPE_GPS_SIGNAL_LOST),
                eq("WARNING"),
                eq("Mất tín hiệu GPS — HDV Nguyễn Văn A · 51B-123.45"),
                eq("Không nhận vị trí mới từ điện thoại HDV Nguyễn Văn A (51B-123.45) trong hơn 90 giây."));
    }

    @Test
    void startupGraceSkipsWhenNeverHadAFix() {
        UUID planId = UUID.randomUUID();
        UUID guideId = UUID.randomUUID();
        Instant now = Instant.parse("2026-08-26T12:00:00Z");
        service.apply(new GpsSignalWatchService.GuideFixRow(
                planId, guideId, "Nguyễn Văn A", "Xe số 01",
                null, now.minusSeconds(30)), now);

        verify(trackingAlertService, never()).raiseOrRefresh(any(), any(), any(), any(), any(), any());
        verify(trackingAlertService, never()).resolveOpen(any(), any(), any(), any());
    }

    @Test
    void neverHadAFixAfterGraceRaisesLostWithGuideAndVehicle() {
        UUID planId = UUID.randomUUID();
        UUID guideId = UUID.randomUUID();
        Instant now = Instant.parse("2026-08-26T12:00:00Z");
        service.apply(new GpsSignalWatchService.GuideFixRow(
                planId, guideId, "Trần Thị B", "Xe số 01",
                null, now.minusSeconds(91)), now);

        verify(trackingAlertService).raiseOrRefresh(
                eq(planId),
                eq(guideId),
                eq(TrackingAlertService.TYPE_GPS_SIGNAL_LOST),
                eq("WARNING"),
                eq("Mất tín hiệu GPS — HDV Trần Thị B · Xe số 01"),
                eq("Chuyến đang chạy nhưng điện thoại HDV Trần Thị B (Xe số 01) chưa gửi vị trí."));
    }

    @Test
    void missingNameAndVehicleUseFallbacks() {
        UUID planId = UUID.randomUUID();
        UUID guideId = UUID.randomUUID();
        Instant now = Instant.parse("2026-08-26T12:00:00Z");
        service.apply(new GpsSignalWatchService.GuideFixRow(
                planId, guideId, null, "  ",
                now.minusSeconds(91), now.minusSeconds(600)), now);

        verify(trackingAlertService).raiseOrRefresh(
                eq(planId),
                eq(guideId),
                eq(TrackingAlertService.TYPE_GPS_SIGNAL_LOST),
                eq("WARNING"),
                eq("Mất tín hiệu GPS — HDV · Xe"),
                eq("Không nhận vị trí mới từ điện thoại HDV HDV (Xe) trong hơn 90 giây."));
    }

    @Test
    void displayHelpersPreferPlateThenExternalThenType() {
        assertEquals("51B-1", GpsSignalWatchService.displayVehicleLabel("51B-1", "Xe số 01", "BUS"));
        assertEquals("Xe số 01", GpsSignalWatchService.displayVehicleLabel(null, "Xe số 01", "BUS"));
        assertEquals("BUS", GpsSignalWatchService.displayVehicleLabel(" ", null, "BUS"));
        assertEquals("Xe", GpsSignalWatchService.displayVehicleLabel(null, null, null));
        assertEquals("HDV", GpsSignalWatchService.displayGuideName(null));
        assertEquals("An", GpsSignalWatchService.displayGuideName(" An "));
    }
}
