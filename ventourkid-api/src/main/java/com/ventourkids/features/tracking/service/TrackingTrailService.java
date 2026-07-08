package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.dto.TrailPointDto;
import com.ventourkids.features.tracking.entity.TelemetryEvent;
import com.ventourkids.features.tracking.repository.TelemetryEventRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class TrackingTrailService {
    private static final Duration DEFAULT_WINDOW = Duration.ofHours(2);
    private static final Duration MAX_WINDOW = Duration.ofHours(2);
    private static final int MAX_TRAIL_POINTS = 500;
    private static final BigDecimal MAX_ACCURACY_METERS = new BigDecimal("100");

    private final TelemetryEventRepository telemetryEventRepository;

    public TrackingTrailService(TelemetryEventRepository telemetryEventRepository) {
        this.telemetryEventRepository = telemetryEventRepository;
    }

    public List<TrailPointDto> getTrail(UUID assignmentId, Instant from, Instant to) {
        Instant effectiveTo = to != null ? to : Instant.now();
        Instant effectiveFrom = from != null ? from : effectiveTo.minus(DEFAULT_WINDOW);
        Instant now = Instant.now();

        if (effectiveFrom.isAfter(effectiveTo)) {
            throw new AppException(
                    TrackingErrorCodes.TRAIL_WINDOW_TOO_LARGE,
                    "Trail window start must be before end",
                    HttpStatus.BAD_REQUEST);
        }
        if (effectiveFrom.isAfter(now) && effectiveTo.isAfter(now)) {
            throw new AppException(
                    TrackingErrorCodes.TRAIL_WINDOW_TOO_LARGE,
                    "Trail window cannot be entirely in the future",
                    HttpStatus.BAD_REQUEST);
        }

        if (Duration.between(effectiveFrom, effectiveTo).compareTo(MAX_WINDOW) > 0) {
            throw new AppException(
                    TrackingErrorCodes.TRAIL_WINDOW_TOO_LARGE,
                    "Requested trail window exceeds maximum allowed of 2 hours",
                    HttpStatus.BAD_REQUEST);
        }

        List<TelemetryEvent> events = telemetryEventRepository.findByAssignmentIdAndRecordedAtBetweenOrderByRecordedAtAsc(
                assignmentId, effectiveFrom, effectiveTo);

        List<TrailPointDto> points = events.stream()
                .filter(this::hasAcceptableAccuracy)
                .map(this::toDto)
                .toList();
        return downsample(points);
    }

    private boolean hasAcceptableAccuracy(TelemetryEvent event) {
        return event.getAccuracyMeters() == null || event.getAccuracyMeters().compareTo(MAX_ACCURACY_METERS) <= 0;
    }

    private List<TrailPointDto> downsample(List<TrailPointDto> points) {
        if (points.size() <= MAX_TRAIL_POINTS) {
            return points;
        }
        List<TrailPointDto> sampled = new ArrayList<>(MAX_TRAIL_POINTS);
        sampled.add(points.get(0));
        int middleSlots = MAX_TRAIL_POINTS - 2;
        int lastIndex = points.size() - 1;
        for (int i = 1; i <= middleSlots; i++) {
            int index = (int) Math.round((double) i * lastIndex / (MAX_TRAIL_POINTS - 1));
            if (index > 0 && index < lastIndex) {
                sampled.add(points.get(index));
            }
        }
        sampled.add(points.get(lastIndex));
        return sampled;
    }

    private TrailPointDto toDto(TelemetryEvent event) {
        return new TrailPointDto(
                event.getLatitude(),
                event.getLongitude(),
                event.getAccuracyMeters(),
                event.getSourceType() != null ? event.getSourceType().name() : "GPS",
                event.getBatteryLevel(),
                event.getRecordedAt()
        );
    }
}
