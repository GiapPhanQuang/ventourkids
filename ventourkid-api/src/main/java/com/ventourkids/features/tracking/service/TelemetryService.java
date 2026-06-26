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
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import com.ventourkids.features.tracking.repository.TelemetryEventRepository;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Locale;
import java.util.Optional;

@Service
public class TelemetryService {
    private final GpsDeviceRepository gpsDeviceRepository;
    private final TrackerAssignmentRepository trackerAssignmentRepository;
    private final TelemetryEventRepository telemetryEventRepository;
    private final DeviceCredentialService deviceCredentialService;
    private final TelemetrySignatureVerifier signatureVerifier;

    public TelemetryService(
            GpsDeviceRepository gpsDeviceRepository,
            TrackerAssignmentRepository trackerAssignmentRepository,
            TelemetryEventRepository telemetryEventRepository,
            DeviceCredentialService deviceCredentialService,
            TelemetrySignatureVerifier signatureVerifier) {
        this.gpsDeviceRepository = gpsDeviceRepository;
        this.trackerAssignmentRepository = trackerAssignmentRepository;
        this.telemetryEventRepository = telemetryEventRepository;
        this.deviceCredentialService = deviceCredentialService;
        this.signatureVerifier = signatureVerifier;
    }

    @Transactional
    public TelemetryIngestionResponse ingestFromRest(RestTelemetryRequest request) {
        return ingest(request, IngestionSource.REST);
    }

    @Transactional
    public TelemetryIngestionResponse ingestFromMqtt(MqttTelemetryPayload payload, String topicDeviceCode) {
        return ingest(payload.toRestRequest(topicDeviceCode), IngestionSource.MQTT);
    }

    private TelemetryIngestionResponse ingest(RestTelemetryRequest request, IngestionSource ingestionSource) {
        GpsDevice device = gpsDeviceRepository.findByDeviceCode(request.deviceCode())
                .orElseThrow(() -> invalidCredential());
        String credential = deviceCredentialService.resolveActiveCredential(device);
        if (!signatureVerifier.verify(request, credential)) {
            throw invalidCredential();
        }

        String nonceHash = signatureVerifier.nonceHash(request.nonce());
        if (telemetryEventRepository.existsByDeviceAndNonceHash(device, nonceHash)) {
            throw new AppException(TrackingErrorCodes.REPLAY_DETECTED, "Telemetry replay detected", HttpStatus.CONFLICT);
        }
        if (request.eventId() != null && telemetryEventRepository.existsByDeviceAndEventId(device, request.eventId())) {
            throw new AppException(TrackingErrorCodes.TELEMETRY_DUPLICATE, "Telemetry event already exists", HttpStatus.CONFLICT);
        }
        if (request.sequenceNo() != null
                && telemetryEventRepository.existsByDeviceAndRecordedAtAndSequenceNo(
                        device, request.recordedAt(), request.sequenceNo())) {
            throw new AppException(TrackingErrorCodes.TELEMETRY_DUPLICATE, "Telemetry event already exists", HttpStatus.CONFLICT);
        }

        telemetryEventRepository.findFirstByDeviceOrderByRecordedAtDesc(device)
                .filter(latest -> request.sequenceNo() != null
                        && latest.getSequenceNo() != null
                        && request.sequenceNo() <= latest.getSequenceNo())
                .ifPresent(latest -> {
                    throw new AppException(
                            TrackingErrorCodes.TELEMETRY_OUT_OF_ORDER,
                            "Telemetry sequence is out of order",
                            HttpStatus.CONFLICT);
                });

        Optional<TrackerAssignment> activeAssignment = trackerAssignmentRepository.findByDeviceAndActiveTrue(device);
        Instant now = Instant.now();
        TelemetryEvent event = new TelemetryEvent();
        event.setDevice(device);
        activeAssignment.map(TrackerAssignment::getId).ifPresent(event::setAssignmentId);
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
}
