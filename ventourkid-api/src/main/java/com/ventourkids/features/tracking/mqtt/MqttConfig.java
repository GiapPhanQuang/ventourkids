package com.ventourkids.features.tracking.mqtt;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "spring.mqtt.tracking")
public record MqttConfig(
        boolean enabled,
        String brokerUrl,
        String topic) {
}
