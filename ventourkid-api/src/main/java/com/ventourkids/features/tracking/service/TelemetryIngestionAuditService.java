package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.tracking.dto.RestTelemetryRequest;
import com.ventourkids.features.tracking.entity.TelemetryIngestionLog;
import com.ventourkids.features.tracking.entity.TelemetryValidationStatus;
import com.ventourkids.features.tracking.repository.TelemetryIngestionLogRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class TelemetryIngestionAuditService {
    private final TelemetryIngestionLogRepository repository;
    private final TelemetrySignatureVerifier signatureVerifier;
    private final TrackingMetricsService metrics;
    private final ObjectMapper objectMapper;

    public TelemetryIngestionAuditService(
            TelemetryIngestionLogRepository repository,
            TelemetrySignatureVerifier signatureVerifier,
            TrackingMetricsService metrics,
            ObjectMapper objectMapper) {
        this.repository = repository;
        this.signatureVerifier = signatureVerifier;
        this.metrics = metrics;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void accepted(RestTelemetryRequest request, TelemetryRequestContext context, UUID telemetryEventId) {
        save(request, context, TelemetryValidationStatus.ACCEPTED, null, null, telemetryEventId);
        metrics.telemetryAccepted(context.source());
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void rejected(
            RestTelemetryRequest request,
            TelemetryRequestContext context,
            String failureCode,
            String failureMessage) {
        save(request, context, TelemetryValidationStatus.REJECTED, failureCode, failureMessage, null);
        metrics.telemetryRejected(context.source(), failureCode);
    }

    private void save(
            RestTelemetryRequest request,
            TelemetryRequestContext context,
            TelemetryValidationStatus status,
            String failureCode,
            String failureMessage,
            UUID telemetryEventId) {
        TelemetryIngestionLog log = new TelemetryIngestionLog();
        log.setDeviceCode(request == null ? null : request.deviceCode());
        log.setIngestionSource(context.source());
        log.setTopic(context.topic());
        log.setIpAddress(trim(context.ipAddress(), 64));
        log.setUserAgent(trim(context.userAgent(), 512));
        log.setReceivedAt(Instant.now());
        log.setValidationStatus(status);
        log.setFailureCode(failureCode);
        log.setFailureMessage(trim(failureMessage, 500));
        log.setTelemetryEventId(telemetryEventId);

        if (request != null) {
            if (request.nonce() != null) {
                log.setNonceHash(signatureVerifier.nonceHash(request.nonce()));
            }
            if (request.signature() != null) {
                log.setSignatureHash(signatureVerifier.signatureHash(request.signature()));
            }
            log.setPayloadHash(signatureVerifier.signatureHash(signatureVerifier.canonicalPayload(request)));
            try {
                log.setPayloadJson(objectMapper.writeValueAsString(sanitizedPayload(request)));
            } catch (Exception ignored) {
                // The hash and validation result remain sufficient for forensic correlation.
            }
        } else {
            log.setPayloadHash(signatureVerifier.signatureHash("unavailable"));
        }
        repository.save(log);
    }

    private Map<String, Object> sanitizedPayload(RestTelemetryRequest request) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("protocolVersion", request.resolvedProtocolVersion());
        payload.put("deviceCode", request.deviceCode());
        payload.put("credentialRef", request.credentialRef());
        payload.put("bootId", request.bootId());
        payload.put("eventId", request.eventId());
        payload.put("sequenceNo", request.sequenceNo());
        payload.put("eventType", request.resolvedEventType());
        payload.put("noncePresent", request.nonce() != null && !request.nonce().isBlank());
        payload.put("signaturePresent", request.signature() != null && !request.signature().isBlank());
        payload.put("positionPresent", request.latitude() != null && request.longitude() != null);
        payload.put("accuracyMeters", request.accuracyMeters());
        payload.put("sourceType", request.sourceType());
        payload.put("batteryLevel", request.batteryLevel());
        payload.put("signalQuality", request.signalQuality());
        payload.put("firmwareVersion", request.firmwareVersion());
        payload.put("buffered", request.isBuffered());
        payload.put("recordedAt", request.recordedAt());
        return payload;
    }

    private String trim(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }
}

