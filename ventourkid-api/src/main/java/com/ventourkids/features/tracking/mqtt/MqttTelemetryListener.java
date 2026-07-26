package com.ventourkids.features.tracking.mqtt;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.tracking.dto.TelemetryDto.TelemetryIngestRequest;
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

    public void handleMessage(String topic, String payload) {
        try {
            log.debug("Received MQTT message on topic {}: {}", topic, payload);
            TelemetryIngestRequest request = objectMapper.readValue(payload, TelemetryIngestRequest.class);
            request.setIngestionSource("MQTT");
            String topicDevice = extractDeviceCode(topic);
            if (topicDevice != null) {
                if (request.getDeviceCode() == null || request.getDeviceCode().isBlank()) {
                    request.setDeviceCode(topicDevice);
                } else if (!request.getDeviceCode().equals(topicDevice)) {
                    log.warn("MQTT topic device {} does not match payload device {}", topicDevice, request.getDeviceCode());
                    return;
                }
            }
            telemetryIngestService.ingestTelemetry(request);
        } catch (Exception e) {
            log.error("Failed to parse or ingest MQTT telemetry from topic {}", topic, e);
        }
    }

    private String extractDeviceCode(String topic) {
        if (topic == null) {
            return null;
        }
        Matcher matcher = TOPIC_DEVICE.matcher(topic);
        return matcher.find() ? matcher.group(1) : null;
    }
}
