package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.entity.TourGuideProfile;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.features.tracking.dto.TelemetryDto.TelemetryIngestRequest;
import com.ventourkids.features.tracking.dto.TelemetryDto.TelemetryIngestResponse;
import com.ventourkids.features.tracking.entity.TelemetryEvent;
import com.ventourkids.features.tracking.repository.TelemetryEventRepository;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class TelemetryIngestService {

    private static final Duration MAX_CLOCK_SKEW = Duration.ofMinutes(10);
    private static final Set<String> ALLOWED_EVENT_TYPES = Set.of("POSITION", "HEARTBEAT");

    private final TelemetryEventRepository telemetryEventRepository;
    private final TelemetrySyncProcessor telemetrySyncProcessor;
    private final TourGuideProfileRepository tourGuideProfileRepository;
    private final OperationVehicleRepository operationVehicleRepository;

    @Transactional
    public TelemetryIngestResponse ingestTelemetry(TelemetryIngestRequest request, UUID actorAccountId) {
        if (actorAccountId == null) {
            throw new AppException("UNAUTHORIZED", "User must be authenticated", HttpStatus.UNAUTHORIZED);
        }
        if (request == null || request.getOperationPlanId() == null) {
            throw new AppException("TELEMETRY_VALIDATION_FAILED", "operationPlanId is required", HttpStatus.BAD_REQUEST);
        }

        TourGuideProfile guide = tourGuideProfileRepository.findByAccount_Id(actorAccountId)
                .orElseThrow(() -> new AppException("TELEMETRY_FORBIDDEN",
                        "Only an assigned tour guide can publish location", HttpStatus.FORBIDDEN));

        OperationVehicle vehicle = operationVehicleRepository
                .findByOperationPlanIdAndTourGuideProfileId(request.getOperationPlanId(), guide.getId())
                .orElseThrow(() -> new AppException("TELEMETRY_FORBIDDEN",
                        "Tour guide is not assigned to a vehicle on this operation plan",
                        HttpStatus.FORBIDDEN));

        String eventType = normalizeEventType(request.getEventType());
        if (!ALLOWED_EVENT_TYPES.contains(eventType)) {
            throw new AppException("TELEMETRY_VALIDATION_FAILED",
                    "eventType must be POSITION or HEARTBEAT", HttpStatus.BAD_REQUEST);
        }
        validateCoordinates(request, eventType);
        validateTimestamp(request);

        Instant now = Instant.now();
        Instant recordedAt = request.getRecordedAt() != null ? request.getRecordedAt() : now;
        String qualityStatus = evaluateQuality(request, eventType);

        TelemetryEvent event = TelemetryEvent.builder()
                .tourGuideId(guide.getId())
                .operationPlanId(request.getOperationPlanId())
                .operationVehicleId(vehicle.getId())
                .eventId(request.getEventId() != null ? request.getEventId() : UUID.randomUUID())
                .ingestionSource("REST")
                .sourceType(request.getSourceType() != null
                        ? request.getSourceType().toUpperCase(Locale.ROOT) : "GPS")
                .eventType(eventType)
                .latitude(request.getLatitude())
                .longitude(request.getLongitude())
                .filteredLatitude(request.getLatitude())
                .filteredLongitude(request.getLongitude())
                .accuracyMeters(request.getAccuracyMeters())
                .headingDegrees(request.getHeadingDegrees())
                .altitudeMeters(request.getAltitudeMeters())
                .batteryLevel(request.getBatteryLevel())
                .qualityStatus(qualityStatus)
                .recordedAt(recordedAt)
                .receivedAt(now)
                .processedAt(now)
                .build();

        event = telemetryEventRepository.save(event);

        if ("ACCEPTED".equals(qualityStatus) || "DEGRADED".equals(qualityStatus)) {
            telemetrySyncProcessor.processTelemetry(event);
        }

        return TelemetryIngestResponse.builder()
                .eventId(event.getId())
                .status(qualityStatus)
                .message("Telemetry ingested")
                .receivedAt(now)
                .build();
    }

    private void validateCoordinates(TelemetryIngestRequest request, String eventType) {
        if ("POSITION".equals(eventType)) {
            if (request.getLatitude() == null || request.getLongitude() == null) {
                throw new AppException("TELEMETRY_VALIDATION_FAILED",
                        "latitude/longitude required for POSITION", HttpStatus.BAD_REQUEST);
            }
        }
    }

    private void validateTimestamp(TelemetryIngestRequest request) {
        if (request.getRecordedAt() == null) {
            return;
        }
        Instant now = Instant.now();
        if (request.getRecordedAt().isAfter(now.plus(MAX_CLOCK_SKEW))
                || request.getRecordedAt().isBefore(now.minus(Duration.ofDays(2)))) {
            throw new AppException("TELEMETRY_VALIDATION_FAILED", "recordedAt out of allowed window",
                    HttpStatus.BAD_REQUEST);
        }
    }

    private String evaluateQuality(TelemetryIngestRequest request, String eventType) {
        if ("HEARTBEAT".equals(eventType)) {
            return "ACCEPTED";
        }
        if (request.getLatitude() == null || request.getLongitude() == null) {
            return "OUTLIER";
        }
        if (request.getAccuracyMeters() != null
                && request.getAccuracyMeters().compareTo(BigDecimal.valueOf(200)) > 0) {
            return "DEGRADED";
        }
        return "ACCEPTED";
    }

    private String normalizeEventType(String eventType) {
        if (eventType == null || eventType.isBlank()) {
            return "POSITION";
        }
        return eventType.trim().toUpperCase(Locale.ROOT);
    }
}
