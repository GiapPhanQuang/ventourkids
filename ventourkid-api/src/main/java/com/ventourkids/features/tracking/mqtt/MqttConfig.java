package com.ventourkids.features.tracking.mqtt;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "spring.mqtt.tracking")
public record MqttConfig(
        boolean enabled,
        String brokerUrl,
        String topic,
        String clientId,
        String username,
        String password,
        Integer qos,
        Long completionTimeoutMillis,
        Boolean requireTls,
        String trustStore,
        String trustStorePassword,
        String trustStoreType,
        Integer keepAliveSeconds,
        Integer maxInflight) {
}
