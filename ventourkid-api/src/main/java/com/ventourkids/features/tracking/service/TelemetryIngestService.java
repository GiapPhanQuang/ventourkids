package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.dto.TelemetryDto.TelemetryIngestRequest;
import com.ventourkids.features.tracking.dto.TelemetryDto.TelemetryIngestResponse;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.GpsDeviceCredential;
import com.ventourkids.features.tracking.entity.TelemetryEvent;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.repository.GpsDeviceCredentialRepository;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import com.ventourkids.features.tracking.repository.TelemetryEventRepository;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class TelemetryIngestService {

    private static final Duration MAX_CLOCK_SKEW = Duration.ofMinutes(10);

    private final GpsDeviceRepository gpsDeviceRepository;
    private final GpsDeviceCredentialRepository gpsDeviceCredentialRepository;
    private final TelemetryEventRepository telemetryEventRepository;
    private final TrackerAssignmentRepository trackerAssignmentRepository;
    private final TelemetrySyncProcessor telemetrySyncProcessor;
    private final TelemetrySignatureVerifier signatureVerifier;
    private final DeviceCredentialCryptoService credentialCryptoService;
    private final UnwiredLabsLocationService unwiredLabsLocationService;

    @Transactional
    public TelemetryIngestResponse ingestTelemetry(TelemetryIngestRequest request) {
        if (request == null || request.getDeviceCode() == null || request.getDeviceCode().isBlank()) {
            throw new AppException("TELEMETRY_VALIDATION_FAILED", "deviceCode is required", HttpStatus.BAD_REQUEST);
        }
        if (request.getNonce() == null || request.getNonce().isBlank()) {
            throw new AppException("TELEMETRY_VALIDATION_FAILED", "nonce is required", HttpStatus.BAD_REQUEST);
        }
        if (request.getSignature() == null || request.getSignature().isBlank()) {
            throw new AppException("INVALID_DEVICE_CREDENTIAL", "signature is required", HttpStatus.UNAUTHORIZED);
        }

        GpsDevice device = gpsDeviceRepository.findByDeviceCode(request.getDeviceCode())
                .orElseThrow(() -> new AppException("INVALID_DEVICE_CREDENTIAL", "Device not found", HttpStatus.UNAUTHORIZED));

        if ("REVOKED".equalsIgnoreCase(device.getProvisioningStatus())
                || "RETIRED".equalsIgnoreCase(device.getDeviceStatus())) {
            throw new AppException("INVALID_DEVICE_CREDENTIAL", "Device is not eligible for ingest", HttpStatus.UNAUTHORIZED);
        }

        GpsDeviceCredential credential = resolveCredential(device, request);
        String secret = credentialCryptoService.decryptSecret(credential.getEncryptedSecret());
        if (!signatureVerifier.verify(request, secret)) {
            throw new AppException("INVALID_DEVICE_CREDENTIAL", "Invalid signature", HttpStatus.UNAUTHORIZED);
        }

        // LBS is server-side: never expose the Unwired token to the tracker.
        if (request.getLatitude() == null || request.getLongitude() == null) {
            unwiredLabsLocationService.locate(request).ifPresent(location -> {
                request.setLatitude(location.latitude()); request.setLongitude(location.longitude());
                request.setAccuracyMeters(location.accuracyMeters()); request.setSourceType("LBS"); request.setEventType("POSITION");
            });
        }

        String eventType = normalizeEventType(request.getEventType());
        validateCoordinates(request, eventType);
        validateTimestamp(request);
        validateReplay(device, request);

        String nonceHash = signatureVerifier.nonceHash(request.getNonce());
        if (telemetryEventRepository.findByNonceHash(nonceHash).isPresent()) {
            throw new AppException("TELEMETRY_REPLAY", "Duplicate nonce", HttpStatus.CONFLICT);
        }

        Optional<TrackerAssignment> activeAssignment =
                trackerAssignmentRepository.findByDeviceIdAndActiveTrue(device.getId());

        Instant now = Instant.now();
        Instant recordedAt = request.getRecordedAt() != null ? request.getRecordedAt() : now;
        String qualityStatus = evaluateQuality(request, eventType);

        TelemetryEvent event = TelemetryEvent.builder()
                .deviceId(device.getId())
                .credentialId(credential.getId())
                .assignmentId(activeAssignment.map(TrackerAssignment::getId).orElse(null))
                .eventId(request.getEventId() != null ? request.getEventId() : UUID.randomUUID())
                .ingestionSource(request.getIngestionSource() != null ? request.getIngestionSource() : "REST")
                .sourceType(request.getSourceType() != null ? request.getSourceType().toUpperCase(Locale.ROOT) : "GPS")
                .eventType(eventType)
                .latitude(request.getLatitude())
                .longitude(request.getLongitude())
                .filteredLatitude(request.getLatitude())
                .filteredLongitude(request.getLongitude())
                .accuracyMeters(request.getAccuracyMeters())
                .speedKph(request.getSpeedKph())
                .headingDegrees(request.getHeadingDegrees())
                .altitudeMeters(request.getAltitudeMeters())
                .batteryLevel(request.getBatteryLevel())
                .signalQuality(request.getSignalQuality())
                .sequenceNo(request.getSequenceNo())
                .bootId(request.getBootId())
                .firmwareVersion(request.getFirmwareVersion())
                .buffered(Boolean.TRUE.equals(request.getBuffered()))
                .nonceHash(nonceHash)
                .signatureHash(signatureVerifier.signatureHash(request.getSignature()))
                .protocolVersion(signatureVerifier.resolvedProtocolVersion(request))
                .qualityStatus(qualityStatus)
                .recordedAt(recordedAt)
                .receivedAt(now)
                .processedAt(now)
                .build();

        event = telemetryEventRepository.save(event);

        updateIngestionCursor(device, request, now);
        updateDeviceState(device, request, eventType, recordedAt, now);
        gpsDeviceRepository.save(device);

        if ("ACCEPTED".equals(qualityStatus) || "DEGRADED".equals(qualityStatus)) {
            telemetrySyncProcessor.processTelemetry(event, device);
        }

        return TelemetryIngestResponse.builder()
                .eventId(event.getId())
                .deviceId(device.getId())
                .assignmentId(event.getAssignmentId())
                .signalStatus(device.getSignalStatus())
                .status(qualityStatus)
                .message("Telemetry ingested")
                .receivedAt(now)
                .build();
    }

    private GpsDeviceCredential resolveCredential(GpsDevice device, TelemetryIngestRequest request) {
        int protocol = signatureVerifier.resolvedProtocolVersion(request);
        if (protocol >= 2) {
            if (request.getCredentialRef() == null || request.getCredentialRef().isBlank()) {
                throw new AppException("INVALID_DEVICE_CREDENTIAL", "credentialRef is required for protocol v2",
                        HttpStatus.UNAUTHORIZED);
            }
            return gpsDeviceCredentialRepository
                    .findByDeviceIdAndStatusAndCredentialRef(device.getId(), "ACTIVE", request.getCredentialRef())
                    .or(() -> gpsDeviceCredentialRepository.findByCredentialRef(request.getCredentialRef())
                            .filter(c -> c.getDeviceId().equals(device.getId()))
                            .filter(c -> "ACTIVE".equalsIgnoreCase(c.getStatus())
                                    || "ROTATED".equalsIgnoreCase(c.getStatus())))
                    .orElseThrow(() -> new AppException("INVALID_DEVICE_CREDENTIAL", "Credential not found",
                            HttpStatus.UNAUTHORIZED));
        }
        return gpsDeviceCredentialRepository.findByDeviceIdAndStatus(device.getId(), "ACTIVE").stream()
                .findFirst()
                .orElseThrow(() -> new AppException("INVALID_DEVICE_CREDENTIAL", "No active credential",
                        HttpStatus.UNAUTHORIZED));
    }

    private void validateCoordinates(TelemetryIngestRequest request, String eventType) {
        if ("POSITION".equals(eventType) || "SOS".equals(eventType)) {
            if (request.getLatitude() == null || request.getLongitude() == null) {
                throw new AppException("TELEMETRY_VALIDATION_FAILED",
                        "latitude/longitude required for " + eventType, HttpStatus.BAD_REQUEST);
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

    private void validateReplay(GpsDevice device, TelemetryIngestRequest request) {
        if (request.getSequenceNo() == null) {
            return;
        }
        UUID bootId = request.getBootId();
        Long highest = device.getIngestionHighestSequenceNo();
        UUID deviceBoot = device.getIngestionBootId();
        if (bootId != null && deviceBoot != null && bootId.equals(deviceBoot)
                && highest != null && request.getSequenceNo() <= highest) {
            throw new AppException("TELEMETRY_REPLAY", "sequence_no not greater than device cursor",
                    HttpStatus.CONFLICT);
        }
    }

    private void updateIngestionCursor(GpsDevice device, TelemetryIngestRequest request, Instant now) {
        UUID bootId = request.getBootId();
        Long sequenceNo = request.getSequenceNo();
        if (bootId != null) {
            if (device.getIngestionBootId() == null || !bootId.equals(device.getIngestionBootId())) {
                device.setIngestionBootId(bootId);
                device.setIngestionHighestSequenceNo(sequenceNo);
                device.setIngestionSequenceGapCount(0L);
            } else if (sequenceNo != null) {
                Long highest = device.getIngestionHighestSequenceNo();
                if (highest != null && sequenceNo > highest + 1) {
                    long gaps = device.getIngestionSequenceGapCount() == null ? 0L : device.getIngestionSequenceGapCount();
                    device.setIngestionSequenceGapCount(gaps + (sequenceNo - highest - 1));
                }
                if (highest == null || sequenceNo > highest) {
                    device.setIngestionHighestSequenceNo(sequenceNo);
                }
            }
        } else if (sequenceNo != null) {
            Long highest = device.getIngestionHighestSequenceNo();
            if (highest == null || sequenceNo > highest) {
                device.setIngestionHighestSequenceNo(sequenceNo);
            }
        }
        if (request.getFirmwareVersion() != null) {
            device.setIngestionFirmwareVersion(request.getFirmwareVersion());
        }
        if (request.getRecordedAt() != null) {
            device.setIngestionHighestRecordedAt(request.getRecordedAt());
        }
        device.setIngestionLastReceivedAt(now);
    }

    private void updateDeviceState(
            GpsDevice device,
            TelemetryIngestRequest request,
            String eventType,
            Instant recordedAt,
            Instant now) {
        device.setLastSeenAt(now);
        device.setLastMessageReceivedAt(now);
        device.setLastAuthenticatedAt(now);
        if ("POSITION".equals(eventType) || "SOS".equals(eventType)) {
            device.setLastPositionRecordedAt(recordedAt);
        } else if ("HEARTBEAT".equals(eventType)) {
            device.setLastHeartbeatAt(now);
        }
        if (request.getBatteryLevel() != null) {
            device.setBatteryLevel(request.getBatteryLevel());
        }
        if (request.getSignalQuality() != null) {
            device.setSignalQuality(request.getSignalQuality());
        }
        device.setSignalStatus("ONLINE");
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
