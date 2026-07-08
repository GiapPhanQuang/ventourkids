package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.dto.TrailPointDto;
import com.ventourkids.features.tracking.entity.TelemetryEvent;
import com.ventourkids.features.tracking.repository.TelemetryEventRepository;
import com.ventourkids.features.tracking.testutil.TelemetryTestFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TrackingTrailServiceTest {
    private TelemetryEventRepository telemetryEventRepository;
    private TrackingTrailService trackingTrailService;

    @BeforeEach
    void setUp() {
        telemetryEventRepository = mock(TelemetryEventRepository.class);
        trackingTrailService = new TrackingTrailService(telemetryEventRepository);
    }

    @Test
    void returnsTrailPointsOrderedAscending() {
        UUID assignmentId = UUID.randomUUID();
        Instant now = Instant.now();
        List<TelemetryEvent> events = TelemetryTestFactory.telemetryTrail(assignmentId, now.minus(1, ChronoUnit.HOURS), 3);
        when(telemetryEventRepository.findByAssignmentIdAndRecordedAtBetweenOrderByRecordedAtAsc(eq(assignmentId), any(), any()))
                .thenReturn(events);

        List<TrailPointDto> trail = trackingTrailService.getTrail(assignmentId, now.minus(2, ChronoUnit.HOURS), now);
        assertThat(trail).hasSize(3);
        assertThat(trail.get(0).recordedAt()).isBeforeOrEqualTo(trail.get(1).recordedAt());
    }

    @Test
    void rejectsWindowExceedingTwoHours() {
        UUID assignmentId = UUID.randomUUID();
        Instant now = Instant.now();
        assertThatThrownBy(() -> trackingTrailService.getTrail(assignmentId, now.minus(3, ChronoUnit.HOURS), now))
                .isInstanceOf(AppException.class)
                .extracting("code")
                .isEqualTo("TRK_TRAIL_WINDOW_TOO_LARGE");
    }

    @Test
    void rejectsInvertedWindow() {
        UUID assignmentId = UUID.randomUUID();
        Instant now = Instant.now();
        assertThatThrownBy(() -> trackingTrailService.getTrail(assignmentId, now, now.minus(1, ChronoUnit.MINUTES)))
                .isInstanceOf(AppException.class)
                .extracting("code")
                .isEqualTo("TRK_TRAIL_WINDOW_TOO_LARGE");
    }

    @Test
    void downsamplingPreservesFirstAndLastPoint() {
        UUID assignmentId = UUID.randomUUID();
        Instant start = Instant.now().minus(1, ChronoUnit.HOURS);
        List<TelemetryEvent> events = TelemetryTestFactory.telemetryTrail(assignmentId, start, 600);
        when(telemetryEventRepository.findByAssignmentIdAndRecordedAtBetweenOrderByRecordedAtAsc(eq(assignmentId), any(), any()))
                .thenReturn(events);

        List<TrailPointDto> trail = trackingTrailService.getTrail(assignmentId, start, start.plus(100, ChronoUnit.MINUTES));

        assertThat(trail).hasSize(500);
        assertThat(trail.get(0).recordedAt()).isEqualTo(events.get(0).getRecordedAt());
        assertThat(trail.get(trail.size() - 1).recordedAt()).isEqualTo(events.get(events.size() - 1).getRecordedAt());
    }

    @Test
    void filtersPoorAccuracyPoints() {
        UUID assignmentId = UUID.randomUUID();
        Instant now = Instant.now();
        TelemetryEvent noisy = TelemetryTestFactory.telemetry(assignmentId, TelemetryTestFactory.DEFAULT_LAT, TelemetryTestFactory.DEFAULT_LNG, now);
        noisy.setAccuracyMeters(new BigDecimal("250"));
        when(telemetryEventRepository.findByAssignmentIdAndRecordedAtBetweenOrderByRecordedAtAsc(eq(assignmentId), any(), any()))
                .thenReturn(List.of(noisy));

        assertThat(trackingTrailService.getTrail(assignmentId, now.minus(1, ChronoUnit.MINUTES), now)).isEmpty();
    }

    @Test
    void defaultsToTwoHourWindowWhenDatesMissing() {
        UUID assignmentId = UUID.randomUUID();
        trackingTrailService.getTrail(assignmentId, null, null);
        verify(telemetryEventRepository).findByAssignmentIdAndRecordedAtBetweenOrderByRecordedAtAsc(eq(assignmentId), any(), any());
    }
}
