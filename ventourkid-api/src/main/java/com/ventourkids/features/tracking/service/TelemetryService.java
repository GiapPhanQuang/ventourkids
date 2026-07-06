package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.dto.MqttTelemetryPayload;
import com.ventourkids.features.tracking.dto.RestTelemetryRequest;
import com.ventourkids.features.tracking.dto.TelemetryIngestionResponse;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.IngestionSource;
import com.ventourkids.features.tracking.entity.SourceType;
import com.ventourkids.features.tracking.entity.TelemetryEvent;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.entity.TrackerState;
import com.ventourkids.features.tracking.config.TrackingIngestionProperties;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import com.ventourkids.features.tracking.repository.TelemetryEventRepository;
import com.ventourkids.features.tracking.repository.TelemetryIngestionLogRepository;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.tracking.entity.TelemetryIngestionLog;
import com.ventourkids.features.tracking.entity.TelemetryValidationStatus;

@Service
public class TelemetryService {
    private final GpsDeviceRepository gpsDeviceRepository;
    private final TrackerAssignmentRepository trackerAssignmentRepository;
    private final TelemetryEventRepository telemetryEventRepository;
    private final DeviceCredentialService deviceCredentialService;
    private final TelemetrySignatureVerifier signatureVerifier;
    private final TelemetryIngestionLogRepository telemetryIngestionLogRepository;
    private final TrackingIngestionProperties trackingIngestionProperties;
    private final TrackingMetricsService trackingMetricsService;

    public TelemetryService(
            GpsDeviceRepository gpsDeviceRepository,
            TrackerAssignmentRepository trackerAssignmentRepository,
            TelemetryEventRepository telemetryEventRepository,
            DeviceCredentialService deviceCredentialService,
            TelemetrySignatureVerifier signatureVerifier,
            TelemetryIngestionLogRepository telemetryIngestionLogRepository,
            TrackingIngestionProperties trackingIngestionProperties,
            TrackingMetricsService trackingMetricsService) {
        this.gpsDeviceRepository = gpsDeviceRepository;
        this.trackerAssignmentRepository = trackerAssignmentRepository;
        this.telemetryEventRepository = telemetryEventRepository;
        this.deviceCredentialService = deviceCredentialService;
        this.signatureVerifier = signatureVerifier;
        this.telemetryIngestionLogRepository = telemetryIngestionLogRepository;
        this.trackingIngestionProperties = trackingIngestionProperties;
        this.trackingMetricsService = trackingMetricsService;
    }

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @Transactional
    public TelemetryIngestionResponse ingestFromRest(RestTelemetryRequest request) {
        return ingest(request, IngestionSource.REST);
    }

    @Transactional
    public TelemetryIngestionResponse ingestFromMqtt(MqttTelemetryPayload payload, String topicDeviceCode) {
        return ingest(payload.toRestRequest(topicDeviceCode), IngestionSource.MQTT);
    }

    private TelemetryIngestionResponse ingest(RestTelemetryRequest request, IngestionSource ingestionSource) {
        GpsDevice device;
        try {
            device = gpsDeviceRepository.findByDeviceCode(request.deviceCode())
                    .orElseThrow(() -> invalidCredential());
        } catch (AppException e) {
            logRejection(request, ingestionSource, TrackingErrorCodes.INVALID_DEVICE_CREDENTIAL, "Device not found");
            throw e;
        }

        String credential = deviceCredentialService.resolveActiveCredential(device);
        if (!signatureVerifier.verify(request, credential)) {
            logRejection(request, ingestionSource, TrackingErrorCodes.INVALID_DEVICE_CREDENTIAL, "Invalid signature");
            throw invalidCredential();
        }

        validateCoordinates(request, ingestionSource);
        validateTimestampDrift(request, ingestionSource);

        String nonceHash = signatureVerifier.nonceHash(request.nonce());
        if (telemetryEventRepository.existsByDeviceAndNonceHash(device, nonceHash)) {
            logRejection(request, ingestionSource, TrackingErrorCodes.REPLAY_DETECTED, "Telemetry replay detected");
            throw new AppException(TrackingErrorCodes.REPLAY_DETECTED, "Telemetry replay detected", HttpStatus.CONFLICT);
        }
        if (request.eventId() != null && telemetryEventRepository.existsByDeviceAndEventId(device, request.eventId())) {
            logRejection(request, ingestionSource, TrackingErrorCodes.TELEMETRY_DUPLICATE, "Telemetry event already exists");
            throw new AppException(TrackingErrorCodes.TELEMETRY_DUPLICATE, "Telemetry event already exists", HttpStatus.CONFLICT);
        }
        if (request.sequenceNo() != null
                && telemetryEventRepository.existsByDeviceAndRecordedAtAndSequenceNo(
                        device, request.recordedAt(), request.sequenceNo())) {
            logRejection(request, ingestionSource, TrackingErrorCodes.TELEMETRY_DUPLICATE, "Telemetry event already exists");
            throw new AppException(TrackingErrorCodes.TELEMETRY_DUPLICATE, "Telemetry event already exists", HttpStatus.CONFLICT);
        }

        telemetryEventRepository.findFirstByDeviceOrderByRecordedAtDesc(device)
                .filter(latest -> request.sequenceNo() != null
                        && latest.getSequenceNo() != null
                        && request.sequenceNo() <= latest.getSequenceNo())
                .ifPresent(latest -> {
                    logRejection(request, ingestionSource, TrackingErrorCodes.TELEMETRY_OUT_OF_ORDER, "Telemetry sequence is out of order");
                    throw new AppException(
                            TrackingErrorCodes.TELEMETRY_OUT_OF_ORDER,
                            "Telemetry sequence is out of order",
                            HttpStatus.CONFLICT);
                });

        Optional<TrackerAssignment> activeAssignment = trackerAssignmentRepository.findByDeviceAndActiveTrue(device);
        Instant now = Instant.now();
        TelemetryEvent event = new TelemetryEvent();
        event.setDevice(device);
        activeAssignment.ifPresent(assignment -> event.setAssignmentId(assignment.getId()));
        event.setEventId(request.eventId());
        event.setSequenceNo(request.sequenceNo());
        event.setNonceHash(nonceHash);
        event.setSignatureHash(signatureVerifier.signatureHash(request.signature()));
        event.setLatitude(request.latitude());
        event.setLongitude(request.longitude());
        event.setAccuracyMeters(request.accuracyMeters());
        event.setSourceType(parseSourceType(request.sourceType()));
        event.setBatteryLevel(request.batteryLevel());
        event.setSignalQuality(request.signalQuality());
        event.setRecordedAt(request.recordedAt());
        event.setReceivedAt(now);
        event.setIngestionSource(ingestionSource);
        TelemetryEvent saved = telemetryEventRepository.save(event);

        device.setLastAuthenticatedAt(now);
        device.setLastSeenAt(request.recordedAt());
        device.setTrackerState(request.batteryLevel() != null && request.batteryLevel() < 20
                ? TrackerState.LOW_BATTERY
                : TrackerState.ACTIVE);
        gpsDeviceRepository.save(device);
        
        logAcceptance(request, ingestionSource, saved.getId());

        return new TelemetryIngestionResponse(
                saved.getId(),
                device.getId(),
                saved.getAssignmentId(),
                device.getTrackerState(),
                saved.getReceivedAt());
    }

    private SourceType parseSourceType(String sourceType) {
        try {
            return SourceType.valueOf(sourceType.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException exception) {
            throw new AppException(
                    TrackingErrorCodes.TELEMETRY_VALIDATION_FAILED,
                    "Telemetry source type is invalid",
                    HttpStatus.BAD_REQUEST);
        }
    }

    private AppException invalidCredential() {
        return new AppException(
                TrackingErrorCodes.INVALID_DEVICE_CREDENTIAL,
                "Device credential is invalid",
                HttpStatus.UNAUTHORIZED);
    }
    
    private void validateCoordinates(RestTelemetryRequest request, IngestionSource source) {
        if (request.latitude() == null || request.longitude() == null) {
            logRejection(request, source, TrackingErrorCodes.TELEMETRY_VALIDATION_FAILED, "Coordinates cannot be null");
            throw new AppException(TrackingErrorCodes.TELEMETRY_VALIDATION_FAILED, "Coordinates cannot be null", HttpStatus.BAD_REQUEST);
        }
        if (request.latitude().compareTo(new BigDecimal("-90")) < 0 || request.latitude().compareTo(new BigDecimal("90")) > 0) {
            logRejection(request, source, TrackingErrorCodes.TELEMETRY_VALIDATION_FAILED, "Invalid latitude");
            throw new AppException(TrackingErrorCodes.TELEMETRY_VALIDATION_FAILED, "Invalid latitude", HttpStatus.BAD_REQUEST);
        }
        if (request.longitude().compareTo(new BigDecimal("-180")) < 0 || request.longitude().compareTo(new BigDecimal("180")) > 0) {
            logRejection(request, source, TrackingErrorCodes.TELEMETRY_VALIDATION_FAILED, "Invalid longitude");
            throw new AppException(TrackingErrorCodes.TELEMETRY_VALIDATION_FAILED, "Invalid longitude", HttpStatus.BAD_REQUEST);
        }
    }
    
    private void validateTimestampDrift(RestTelemetryRequest request, IngestionSource source) {
        if (request.recordedAt() == null) {
            logRejection(request, source, TrackingErrorCodes.TELEMETRY_VALIDATION_FAILED, "RecordedAt cannot be null");
            throw new AppException(TrackingErrorCodes.TELEMETRY_VALIDATION_FAILED, "RecordedAt cannot be null", HttpStatus.BAD_REQUEST);
        }
        Instant now = Instant.now();
        Duration drift = Duration.between(request.recordedAt(), now).abs();
        if (drift.compareTo(trackingIngestionProperties.getMaxTimestampDrift()) > 0) {
            logRejection(request, source, TrackingErrorCodes.TELEMETRY_VALIDATION_FAILED, "Timestamp drift exceeds tolerance");
            throw new AppException(TrackingErrorCodes.TELEMETRY_VALIDATION_FAILED, "Timestamp drift exceeds tolerance", HttpStatus.BAD_REQUEST);
        }
    }

    private void logAcceptance(RestTelemetryRequest request, IngestionSource source, UUID eventId) {
        saveLog(request, source, TelemetryValidationStatus.ACCEPTED, null, null, eventId);
        trackingMetricsService.telemetryAccepted(source);
    }

    private void logRejection(RestTelemetryRequest request, IngestionSource source, String failureCode, String failureMessage) {
        saveLog(request, source, TelemetryValidationStatus.REJECTED, failureCode, failureMessage, null);
        trackingMetricsService.telemetryRejected(source, failureCode);
    }

    private void saveLog(RestTelemetryRequest request, IngestionSource source, TelemetryValidationStatus status, String failureCode, String failureMessage, UUID eventId) {
        TelemetryIngestionLog log = new TelemetryIngestionLog();
        log.setDeviceCode(request.deviceCode());
        log.setIngestionSource(source);
        log.setReceivedAt(Instant.now());
        log.setValidationStatus(status);
        log.setFailureCode(failureCode);
        log.setFailureMessage(failureMessage);
        log.setTelemetryEventId(eventId);
        
        if (request.nonce() != null) {
            log.setNonceHash(signatureVerifier.nonceHash(request.nonce()));
        }
        if (request.signature() != null) {
            log.setSignatureHash(signatureVerifier.signatureHash(request.signature()));
        }
        
        try {
            String json = objectMapper.writeValueAsString(sanitizedPayload(request));
            log.setPayloadJson(json);
            log.setPayloadHash(signatureVerifier.signatureHash(json)); 
        } catch (Exception e) {
            log.setPayloadHash(signatureVerifier.signatureHash("payload-json-unavailable"));
        }
        
        telemetryIngestionLogRepository.save(log);
    }

    private Map<String, Object> sanitizedPayload(RestTelemetryRequest request) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("deviceCode", request.deviceCode());
        payload.put("eventId", request.eventId());
        payload.put("sequenceNo", request.sequenceNo());
        payload.put("noncePresent", request.nonce() != null && !request.nonce().isBlank());
        payload.put("signaturePresent", request.signature() != null && !request.signature().isBlank());
        payload.put("latitude", request.latitude());
        payload.put("longitude", request.longitude());
        payload.put("accuracyMeters", request.accuracyMeters());
        payload.put("sourceType", request.sourceType());
        payload.put("batteryLevel", request.batteryLevel());
        payload.put("signalQuality", request.signalQuality());
        payload.put("recordedAt", request.recordedAt());
        return payload;
    }
}
