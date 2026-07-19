package com.ventourkids.features.tracking.mqtt;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.dto.MqttTelemetryPayload;
import com.ventourkids.features.tracking.service.TelemetryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(prefix = "spring.mqtt.tracking", name = "enabled", havingValue = "true")
public class MqttTelemetryListener {
    private static final Logger LOGGER = LoggerFactory.getLogger(MqttTelemetryListener.class);
    private static final String LEGACY_TOPIC_PREFIX = "ventourkids/tracking/devices/";
    private static final String V2_TOPIC_PREFIX = "ventourkids/v1/devices/";
    private static final String TOPIC_SUFFIX = "/telemetry";

    private final ObjectMapper objectMapper;
    private final TelemetryService telemetryService;

    public MqttTelemetryListener(ObjectMapper objectMapper, TelemetryService telemetryService) {
        this.objectMapper = objectMapper;
        this.telemetryService = telemetryService;
    }

    public void handleMessage(String topic, String payload) {
        String topicDeviceCode = extractDeviceCode(topic);
        if (topicDeviceCode == null) {
            LOGGER.warn("Discarded tracking MQTT message from invalid topic");
            return;
        }
        try {
            MqttTelemetryPayload telemetryPayload = objectMapper.readValue(payload, MqttTelemetryPayload.class);
            telemetryService.ingestFromMqtt(telemetryPayload, topicDeviceCode);
        } catch (AppException exception) {
            LOGGER.warn(
                    "Discarded invalid tracking MQTT telemetry message: code={} message={}",
                    exception.getCode(),
                    exception.getMessage());
        } catch (Exception exception) {
            LOGGER.warn("Discarded invalid tracking MQTT telemetry message: {}", exception.getClass().getSimpleName());
        }
    }

    String extractDeviceCode(String topic) {
        if (topic == null || !topic.endsWith(TOPIC_SUFFIX)) {
            return null;
        }
        String unsharedTopic = topic.startsWith("$share/")
                ? topic.substring(topic.indexOf('/', "$share/".length()) + 1)
                : topic;
        String prefix = unsharedTopic.startsWith(V2_TOPIC_PREFIX) ? V2_TOPIC_PREFIX : LEGACY_TOPIC_PREFIX;
        if (!unsharedTopic.startsWith(prefix)) {
            return null;
        }
        String deviceCode = unsharedTopic.substring(prefix.length(), unsharedTopic.length() - TOPIC_SUFFIX.length());
        return deviceCode.isBlank() || deviceCode.contains("/") ? null : deviceCode;
    }
}
