package com.ventourkids.features.tracking.mqtt;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.tracking.dto.TelemetryDto.TelemetryIngestRequest;
import com.ventourkids.features.tracking.entity.GpsDeviceCredential;
import com.ventourkids.features.tracking.repository.GpsDeviceCredentialRepository;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import com.ventourkids.features.tracking.service.TelemetryIngestService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Component
@RequiredArgsConstructor
public class MqttTelemetryListener {

    private static final Pattern TOPIC_DEVICE = Pattern.compile(".*/devices/([^/]+)/telemetry$");

    private final TelemetryIngestService telemetryIngestService;
    private final ObjectMapper objectMapper;
    private final GpsDeviceCredentialRepository credentialRepository;
    private final GpsDeviceRepository deviceRepository;

    public void handleMessage(String topic, String payload) {
        try {
            log.info("Received MQTT telemetry: topic={}, payloadBytes={}",
                    topic, payload == null ? 0 : payload.getBytes(java.nio.charset.StandardCharsets.UTF_8).length);
            TelemetryIngestRequest request = objectMapper.readValue(payload, TelemetryIngestRequest.class);
            request.setIngestionSource("MQTT");
            String mqttUsername = extractMqttUsername(topic);
            if (mqttUsername == null) {
                log.warn("Ignoring telemetry from topic without a device identity: {}", topic);
                return;
            }
            GpsDeviceCredential credential = credentialRepository
                    .findByMqttUsernameAndStatus(mqttUsername, "ACTIVE")
                    .orElse(null);
            if (credential == null) {
                log.warn("Ignoring telemetry from unknown or inactive MQTT username {}", mqttUsername);
                return;
            }
            String deviceCode = deviceRepository.findById(credential.getDeviceId())
                    .map(device -> device.getDeviceCode())
                    .orElse(null);
            if (deviceCode == null) {
                log.warn("Ignoring telemetry: credential {} points to missing device {}",
                        credential.getCredentialRef(), credential.getDeviceId());
                return;
            }
            if (request.getDeviceCode() != null && !request.getDeviceCode().isBlank()
                    && !request.getDeviceCode().equals(deviceCode)) {
                log.warn("MQTT username {} resolves to device {}, but payload claims {}",
                        mqttUsername, deviceCode, request.getDeviceCode());
                return;
            }
            // Topic access is authorized by Mosquitto for mqttUsername. Resolve it server-side
            // instead of trusting a client-provided deviceCode.
            request.setDeviceCode(deviceCode);
            var response = telemetryIngestService.ingestTelemetry(request);
            log.info("MQTT telemetry ingested: topic={}, deviceCode={}, eventId={}, status={}",
                    topic, deviceCode, response.getEventId(), response.getStatus());
        } catch (Exception e) {
            log.error("Failed to parse or ingest MQTT telemetry from topic {}", topic, e);
        }
    }

    private String extractMqttUsername(String topic) {
        if (topic == null) {
            return null;
        }
        Matcher matcher = TOPIC_DEVICE.matcher(topic);
        return matcher.find() ? matcher.group(1) : null;
    }
}
