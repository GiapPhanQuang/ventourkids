package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.config.TrackingIngestionProperties;
import com.ventourkids.features.tracking.dto.MqttTelemetryPayload;
import com.ventourkids.features.tracking.dto.RestTelemetryRequest;
import com.ventourkids.features.tracking.dto.TelemetryIngestionResponse;
import com.ventourkids.features.tracking.entity.DeviceIngestionState;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.GpsDeviceCredential;
import com.ventourkids.features.tracking.entity.IngestionSource;
import com.ventourkids.features.tracking.entity.SourceType;
import com.ventourkids.features.tracking.entity.TelemetryEvent;
import com.ventourkids.features.tracking.entity.TelemetryEventType;
import com.ventourkids.features.tracking.entity.TelemetryQualityStatus;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.entity.TrackerState;
import com.ventourkids.features.tracking.entity.TrackingProcessingOutbox;
import com.ventourkids.features.tracking.repository.DeviceIngestionStateRepository;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import com.ventourkids.features.tracking.repository.TelemetryEventRepository;
import com.ventourkids.features.tracking.repository.TelemetryIngestionLogRepository;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import com.ventourkids.features.tracking.repository.TrackingProcessingOutboxRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
public class TelemetryService {
    private final GpsDeviceRepository gpsDeviceRepository;
    private final TrackerAssignmentRepository trackerAssignmentRepository;
    private final TelemetryEventRepository telemetryEventRepository;
    private final DeviceCredentialService deviceCredentialService;
    private final TelemetrySignatureVerifier signatureVerifier;
    private final TrackingIngestionProperties properties;
    private final TelemetryIngestionAuditService ingestionAuditService;
    private final DeviceIngestionStateRepository ingestionStateRepository;
    private final TrackingProcessingOutboxRepository outboxRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;

    @Autowired
    public TelemetryService(
            GpsDeviceRepository gpsDeviceRepository,
            TrackerAssignmentRepository trackerAssignmentRepository,
            TelemetryEventRepository telemetryEventRepository,
            DeviceCredentialService deviceCredentialService,
            TelemetrySignatureVerifier signatureVerifier,
            TrackingIngestionProperties properties,
            TelemetryIngestionAuditService ingestionAuditService,
            DeviceIngestionStateRepository ingestionStateRepository,
            TrackingProcessingOutboxRepository outboxRepository,
            ApplicationEventPublisher eventPublisher,
            ObjectMapper objectMapper) {
        this.gpsDeviceRepository = gpsDeviceRepository;
        this.trackerAssignmentRepository = trackerAssignmentRepository;
        this.telemetryEventRepository = telemetryEventRepository;
        this.deviceCredentialService = deviceCredentialService;
        this.signatureVerifier = signatureVerifier;
        this.properties = properties;
        this.ingestionAuditService = ingestionAuditService;
        this.ingestionStateRepository = ingestionStateRepository;
        this.outboxRepository = outboxRepository;
        this.eventPublisher = eventPublisher;
        this.objectMapper = objectMapper;
    }

    public TelemetryService(
            GpsDeviceRepository gpsDeviceRepository,
            TrackerAssignmentRepository trackerAssignmentRepository,
            TelemetryEventRepository telemetryEventRepository,
            DeviceCredentialService deviceCredentialService,
            TelemetrySignatureVerifier signatureVerifier,
            TelemetryIngestionLogRepository ingestionLogRepository,
            TrackingIngestionProperties properties,
            TrackingMetricsService metrics) {
        this(gpsDeviceRepository, trackerAssignmentRepository, telemetryEventRepository,
                deviceCredentialService, signatureVerifier, properties,
                new TelemetryIngestionAuditService(
                        ingestionLogRepository, signatureVerifier, metrics, new ObjectMapper().findAndRegisterModules()),
                null, null, null, new ObjectMapper().findAndRegisterModules());
    }

    @Transactional
    public TelemetryIngestionResponse ingestFromRest(RestTelemetryRequest request) {
        return ingest(request, TelemetryRequestContext.rest(null, null));
    }

    @Transactional
    public TelemetryIngestionResponse ingestFromRest(RestTelemetryRequest request, String ipAddress, String userAgent) {
        return ingest(request, TelemetryRequestContext.rest(ipAddress, userAgent));
    }

    @Transactional
    public TelemetryIngestionResponse ingestFromMqtt(MqttTelemetryPayload payload, String topicDeviceCode) {
        return ingestFromMqtt(payload, topicDeviceCode,
                "ventourkids/v1/devices/" + topicDeviceCode + "/telemetry");
    }

    @Transactional
    public TelemetryIngestionResponse ingestFromMqtt(
            MqttTelemetryPayload payload,
            String topicDeviceCode,
            String topic) {
        if (payload.deviceCode() != null
                && !payload.deviceCode().isBlank()
                && !payload.deviceCode().equals(topicDeviceCode)) {
            RestTelemetryRequest request = payload.toRestRequest(topicDeviceCode);
            throw reject(request, TelemetryRequestContext.mqtt(topic),
                    TrackingErrorCodes.TELEMETRY_VALIDATION_FAILED,
                    "MQTT topic device does not match payload device",
                    HttpStatus.BAD_REQUEST);
        }
        return ingest(payload.toRestRequest(topicDeviceCode), TelemetryRequestContext.mqtt(topic));
    }

    private TelemetryIngestionResponse ingest(RestTelemetryRequest request, TelemetryRequestContext context) {
        GpsDevice device = gpsDeviceRepository.findByDeviceCode(request.deviceCode()).orElse(null);
        if (device == null) {
            throw reject(request, context, TrackingErrorCodes.INVALID_DEVICE_CREDENTIAL,
                    "Device not found", HttpStatus.UNAUTHORIZED);
        }

        ResolvedSecret resolvedSecret = resolveSecret(device, request, context);
        if (!signatureVerifier.verify(request, resolvedSecret.secret())) {
            throw reject(request, context, TrackingErrorCodes.INVALID_DEVICE_CREDENTIAL,
                    "Invalid signature", HttpStatus.UNAUTHORIZED);
        }

        TelemetryEventType eventType = parseEventType(request, context);
        validateProtocol(request, eventType, context);
        validateCoordinates(request, eventType, context);
        validateTimestamp(request, context);
        validateReplay(device, request, context);

        Optional<TrackerAssignment> activeAssignment = trackerAssignmentRepository.findByDeviceAndActiveTrue(device);
        Instant now = Instant.now();
        TelemetryEvent event = mapEvent(device, resolvedSecret.credential(), activeAssignment, request, eventType, context.source(), now);
        TelemetryEvent saved = telemetryEventRepository.save(event);

        updateIngestionState(device, request, now);
        updateDeviceState(device, request, eventType, now);
        gpsDeviceRepository.save(device);
        createOutbox(saved, device, activeAssignment.orElse(null));
        ingestionAuditService.accepted(request, context, saved.getId());

        if (eventPublisher != null) {
            eventPublisher.publishEvent(new TelemetryAcceptedEvent(saved.getId()));
        }
        return new TelemetryIngestionResponse(
                saved.getId(), device.getId(), saved.getAssignmentId(), device.getTrackerState(), saved.getReceivedAt());
    }

    private ResolvedSecret resolveSecret(
            GpsDevice device,
            RestTelemetryRequest request,
            TelemetryRequestContext context) {
        try {
            if (request.resolvedProtocolVersion() < 2) {
                return new ResolvedSecret(null, deviceCredentialService.resolveActiveCredential(device));
            }
            DeviceCredentialService.ResolvedCredential resolved = deviceCredentialService.resolveCredential(
                    device, request.credentialRef(), request.recordedAt(), request.isBuffered());
            return new ResolvedSecret(resolved.credential(), resolved.secret());
        } catch (AppException exception) {
            throw reject(request, context, TrackingErrorCodes.INVALID_DEVICE_CREDENTIAL,
                    "Device credential is invalid", HttpStatus.UNAUTHORIZED);
        }
    }

    private void validateProtocol(
            RestTelemetryRequest request,
            TelemetryEventType eventType,
            TelemetryRequestContext context) {
        if (request.resolvedProtocolVersion() < 1 || request.resolvedProtocolVersion() > 2) {
            throw reject(request, context, TrackingErrorCodes.TELEMETRY_VALIDATION_FAILED,
                    "Unsupported telemetry protocol version", HttpStatus.BAD_REQUEST);
        }
        if (request.resolvedProtocolVersion() >= 2) {
            if (request.credentialRef() == null || request.credentialRef().isBlank()
                    || request.bootId() == null || request.eventId() == null || request.sequenceNo() == null
                    || request.sequenceNo() < 0 || !hasCanonical128BitNonce(request.nonce())) {
                throw reject(request, context, TrackingErrorCodes.TELEMETRY_VALIDATION_FAILED,
                        "Protocol v2 requires credentialRef, bootId, eventId, non-negative sequence and a 128-bit nonce",
                        HttpStatus.BAD_REQUEST);
            }
        }
        if (eventType == TelemetryEventType.POSITION
                && (request.sourceType() == null || request.sourceType().isBlank())) {
            throw reject(request, context, TrackingErrorCodes.TELEMETRY_VALIDATION_FAILED,
                    "Position source type is required", HttpStatus.BAD_REQUEST);
        }
        if (request.sourceType() != null && !request.sourceType().isBlank()) {
            try {
                SourceType.valueOf(request.sourceType().trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException exception) {
                throw reject(request, context, TrackingErrorCodes.TELEMETRY_VALIDATION_FAILED,
                        "Telemetry source type is invalid", HttpStatus.BAD_REQUEST);
            }
        }
    }

    private boolean hasCanonical128BitNonce(String nonce) {
        if (nonce == null || nonce.isBlank()) {
            return false;
        }
        try {
            byte[] decoded = java.util.Base64.getUrlDecoder().decode(nonce);
            return decoded.length == 16
                    && java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(decoded).equals(nonce);
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private void validateCoordinates(
            RestTelemetryRequest request,
            TelemetryEventType eventType,
            TelemetryRequestContext context) {
        if (eventType == TelemetryEventType.POSITION
                && (request.latitude() == null || request.longitude() == null)) {
            throw reject(request, context, TrackingErrorCodes.TELEMETRY_VALIDATION_FAILED,
                    "Position coordinates are required", HttpStatus.BAD_REQUEST);
        }
        if (request.latitude() != null
                && (request.latitude().compareTo(new BigDecimal("-90")) < 0
                || request.latitude().compareTo(new BigDecimal("90")) > 0)) {
            throw reject(request, context, TrackingErrorCodes.TELEMETRY_VALIDATION_FAILED,
                    "Invalid latitude", HttpStatus.BAD_REQUEST);
        }
        if (request.longitude() != null
                && (request.longitude().compareTo(new BigDecimal("-180")) < 0
                || request.longitude().compareTo(new BigDecimal("180")) > 0)) {
            throw reject(request, context, TrackingErrorCodes.TELEMETRY_VALIDATION_FAILED,
                    "Invalid longitude", HttpStatus.BAD_REQUEST);
        }
        if (request.accuracyMeters() != null && request.accuracyMeters().signum() < 0) {
            throw reject(request, context, TrackingErrorCodes.TELEMETRY_VALIDATION_FAILED,
                    "Accuracy cannot be negative", HttpStatus.BAD_REQUEST);
        }
        if (request.speedKph() != null && request.speedKph().signum() < 0) {
            throw reject(request, context, TrackingErrorCodes.TELEMETRY_VALIDATION_FAILED,
                    "Speed cannot be negative", HttpStatus.BAD_REQUEST);
        }
        if (request.headingDegrees() != null
                && (request.headingDegrees().signum() < 0
                || request.headingDegrees().compareTo(new BigDecimal("360")) >= 0)) {
            throw reject(request, context, TrackingErrorCodes.TELEMETRY_VALIDATION_FAILED,
                    "Heading must be between 0 (inclusive) and 360 (exclusive)", HttpStatus.BAD_REQUEST);
        }
        if ((request.batteryLevel() != null && (request.batteryLevel() < 0 || request.batteryLevel() > 100))
                || (request.signalQuality() != null
                && (request.signalQuality() < 0 || request.signalQuality() > 100))) {
            throw reject(request, context, TrackingErrorCodes.TELEMETRY_VALIDATION_FAILED,
                    "Battery and signal values must be between 0 and 100", HttpStatus.BAD_REQUEST);
        }
    }

    private void validateTimestamp(RestTelemetryRequest request, TelemetryRequestContext context) {
        if (request.recordedAt() == null) {
            throw reject(request, context, TrackingErrorCodes.TELEMETRY_VALIDATION_FAILED,
                    "RecordedAt is required", HttpStatus.BAD_REQUEST);
        }
        Instant now = Instant.now();
        if (request.recordedAt().isAfter(now.plus(properties.getMaxTimestampDrift()))) {
            throw reject(request, context, TrackingErrorCodes.TELEMETRY_VALIDATION_FAILED,
                    "Telemetry timestamp is too far in the future", HttpStatus.BAD_REQUEST);
        }
        Duration age = Duration.between(request.recordedAt(), now);
        Duration maxAge = request.isBuffered() ? properties.getMaxOfflineAge() : properties.getMaxTimestampDrift();
        if (age.compareTo(maxAge) > 0) {
            throw reject(request, context, TrackingErrorCodes.TELEMETRY_VALIDATION_FAILED,
                    "Telemetry timestamp exceeds the accepted age", HttpStatus.BAD_REQUEST);
        }
    }

    private void validateReplay(GpsDevice device, RestTelemetryRequest request, TelemetryRequestContext context) {
        String nonceHash = signatureVerifier.nonceHash(request.nonce());
        if (telemetryEventRepository.existsByDeviceAndNonceHash(device, nonceHash)) {
            throw reject(request, context, TrackingErrorCodes.REPLAY_DETECTED,
                    "Telemetry replay detected", HttpStatus.CONFLICT);
        }
        if (request.eventId() != null && telemetryEventRepository.existsByDeviceAndEventId(device, request.eventId())) {
            throw reject(request, context, TrackingErrorCodes.TELEMETRY_DUPLICATE,
                    "Telemetry event already exists", HttpStatus.CONFLICT);
        }
        if (request.resolvedProtocolVersion() >= 2) {
            if (telemetryEventRepository.existsByDeviceAndBootIdAndSequenceNo(
                    device, request.bootId(), request.sequenceNo())) {
                throw reject(request, context, TrackingErrorCodes.TELEMETRY_DUPLICATE,
                        "Telemetry sequence already exists in this boot session", HttpStatus.CONFLICT);
            }
            return;
        }
        if (request.sequenceNo() != null
                && telemetryEventRepository.existsByDeviceAndRecordedAtAndSequenceNo(
                device, request.recordedAt(), request.sequenceNo())) {
            throw reject(request, context, TrackingErrorCodes.TELEMETRY_DUPLICATE,
                    "Telemetry event already exists", HttpStatus.CONFLICT);
        }
        telemetryEventRepository.findFirstByDeviceOrderByRecordedAtDesc(device)
                .filter(latest -> request.sequenceNo() != null
                        && latest.getSequenceNo() != null
                        && request.sequenceNo() <= latest.getSequenceNo())
                .ifPresent(latest -> {
                    throw reject(request, context, TrackingErrorCodes.TELEMETRY_OUT_OF_ORDER,
                            "Telemetry sequence is out of order", HttpStatus.CONFLICT);
                });
    }

    private TelemetryEvent mapEvent(
            GpsDevice device,
            GpsDeviceCredential credential,
            Optional<TrackerAssignment> activeAssignment,
            RestTelemetryRequest request,
            TelemetryEventType eventType,
            IngestionSource source,
            Instant receivedAt) {
        TelemetryEvent event = new TelemetryEvent();
        event.setDevice(device);
        activeAssignment.ifPresent(value -> event.setAssignmentId(value.getId()));
        event.setCredentialId(credential == null ? null : credential.getId());
        event.setProtocolVersion(request.resolvedProtocolVersion());
        event.setBootId(request.bootId());
        event.setEventId(request.eventId());
        event.setSequenceNo(request.sequenceNo());
        event.setEventType(eventType);
        event.setNonceHash(signatureVerifier.nonceHash(request.nonce()));
        event.setSignatureHash(signatureVerifier.signatureHash(request.signature()));
        event.setLatitude(request.latitude());
        event.setLongitude(request.longitude());
        event.setAccuracyMeters(request.accuracyMeters());
        event.setSourceType(parseSourceType(request.sourceType()));
        event.setSpeedKph(request.speedKph());
        event.setHeadingDegrees(request.headingDegrees());
        event.setAltitudeMeters(request.altitudeMeters());
        event.setBatteryLevel(request.batteryLevel());
        event.setSignalQuality(request.signalQuality());
        event.setFirmwareVersion(request.firmwareVersion());
        event.setBuffered(request.isBuffered());
        event.setQualityStatus(TelemetryQualityStatus.UNPROCESSED);
        event.setRecordedAt(request.recordedAt());
        event.setReceivedAt(receivedAt);
        event.setIngestionSource(source);
        return event;
    }

    private void updateIngestionState(GpsDevice device, RestTelemetryRequest request, Instant now) {
        if (ingestionStateRepository == null || request.bootId() == null || request.sequenceNo() == null) {
            return;
        }
        DeviceIngestionState state = ingestionStateRepository
                .findByDeviceIdAndBootId(device.getId(), request.bootId())
                .orElseGet(DeviceIngestionState::new);
        if (state.getDeviceId() == null) {
            state.setDeviceId(device.getId());
            state.setBootId(request.bootId());
        }
        if (request.sequenceNo() > state.getHighestSequenceNo()) {
            if (state.getHighestSequenceNo() >= 0 && request.sequenceNo() > state.getHighestSequenceNo() + 1) {
                state.setSequenceGapCount(state.getSequenceGapCount()
                        + request.sequenceNo() - state.getHighestSequenceNo() - 1);
            }
            state.setHighestSequenceNo(request.sequenceNo());
            state.setHighestRecordedAt(request.recordedAt());
        }
        state.setLastReceivedAt(now);
        state.setFirmwareVersion(request.firmwareVersion());
        ingestionStateRepository.save(state);
    }

    private void updateDeviceState(
            GpsDevice device,
            RestTelemetryRequest request,
            TelemetryEventType eventType,
            Instant now) {
        device.setLastAuthenticatedAt(now);
        if (request.isBuffered()) {
            return;
        }
        device.setLastMessageReceivedAt(now);
        device.setLastSeenAt(now);
        device.setBatteryLevel(request.batteryLevel());
        device.setSignalQuality(request.signalQuality());
        if (eventType == TelemetryEventType.HEARTBEAT) {
            device.setLastHeartbeatAt(now);
        }
        if (eventType == TelemetryEventType.POSITION
                && (device.getLastPositionRecordedAt() == null
                || request.recordedAt().isAfter(device.getLastPositionRecordedAt()))) {
            device.setLastPositionRecordedAt(request.recordedAt());
        }
        device.setTrackerState(request.batteryLevel() != null && request.batteryLevel() < 20
                ? TrackerState.LOW_BATTERY
                : TrackerState.ACTIVE);
    }

    private void createOutbox(TelemetryEvent event, GpsDevice device, TrackerAssignment assignment) {
        if (outboxRepository == null || event.getId() == null) {
            return;
        }
        TrackingProcessingOutbox outbox = new TrackingProcessingOutbox();
        outbox.setTelemetryEventId(event.getId());
        outbox.setAggregateKey(device.getId().toString());
        outbox.setEventType("TELEMETRY_ACCEPTED");
        try {
            outbox.setPayload(objectMapper.writeValueAsString(new OutboxPayload(
                    event.getId(), device.getId(), assignment == null ? null : assignment.getId(),
                    assignment == null ? null : assignment.getOperationPlanId(), event.getRecordedAt())));
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to serialize tracking outbox event", exception);
        }
        outboxRepository.save(outbox);
    }

    private TelemetryEventType parseEventType(RestTelemetryRequest request, TelemetryRequestContext context) {
        try {
            return TelemetryEventType.valueOf(request.resolvedEventType().trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException exception) {
            throw reject(request, context, TrackingErrorCodes.TELEMETRY_VALIDATION_FAILED,
                    "Telemetry event type is invalid", HttpStatus.BAD_REQUEST);
        }
    }

    private SourceType parseSourceType(String sourceType) {
        if (sourceType == null || sourceType.isBlank()) {
            return SourceType.GPS;
        }
        try {
            return SourceType.valueOf(sourceType.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException exception) {
            throw new AppException(TrackingErrorCodes.TELEMETRY_VALIDATION_FAILED,
                    "Telemetry source type is invalid", HttpStatus.BAD_REQUEST);
        }
    }

    private AppException reject(
            RestTelemetryRequest request,
            TelemetryRequestContext context,
            String code,
            String message,
            HttpStatus status) {
        ingestionAuditService.rejected(request, context, code, message);
        return new AppException(code, message, status);
    }

    private record ResolvedSecret(GpsDeviceCredential credential, String secret) {
    }

    private record OutboxPayload(
            UUID telemetryEventId,
            UUID deviceId,
            UUID assignmentId,
            UUID operationPlanId,
            Instant recordedAt) {
    }

    public record TelemetryAcceptedEvent(UUID telemetryEventId) {
    }
}
