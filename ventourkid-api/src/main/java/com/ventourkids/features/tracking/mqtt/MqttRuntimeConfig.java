package com.ventourkids.features.tracking.mqtt;

import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.integration.dsl.IntegrationFlow;
import org.springframework.integration.mqtt.core.DefaultMqttPahoClientFactory;
import org.springframework.integration.mqtt.core.MqttPahoClientFactory;
import org.springframework.integration.mqtt.inbound.MqttPahoMessageDrivenChannelAdapter;
import org.springframework.integration.mqtt.support.DefaultPahoMessageConverter;
import org.springframework.integration.mqtt.support.MqttHeaders;

@Configuration
@EnableConfigurationProperties(MqttConfig.class)
@ConditionalOnProperty(prefix = "spring.mqtt.tracking", name = "enabled", havingValue = "true")
public class MqttRuntimeConfig {
    private static final String DEFAULT_TOPIC = "$share/ventourkids-ingestors/ventourkids/v1/devices/+/telemetry";
    private static final String DEFAULT_CLIENT_ID = "ventourkids-api-tracking-ingestion";

    @Bean
    public MqttPahoClientFactory trackingMqttClientFactory(MqttConfig config) {
        MqttConnectOptions options = new MqttConnectOptions();
        options.setServerURIs(new String[] { config.brokerUrl() });
        options.setAutomaticReconnect(true);
        options.setCleanSession(false);
        options.setKeepAliveInterval(config.keepAliveSeconds() == null ? 30 : config.keepAliveSeconds());
        options.setMaxInflight(config.maxInflight() == null ? 100 : config.maxInflight());
        if (Boolean.TRUE.equals(config.requireTls())
                && config.brokerUrl() != null
                && !config.brokerUrl().startsWith("ssl://")
                && !config.brokerUrl().startsWith("wss://")) {
            throw new IllegalStateException("Tracking MQTT requires an ssl:// or wss:// broker URL");
        }
        if (config.trustStore() != null && !config.trustStore().isBlank()) {
            java.util.Properties ssl = new java.util.Properties();
            ssl.setProperty("com.ibm.ssl.trustStore", config.trustStore());
            ssl.setProperty("com.ibm.ssl.trustStoreType",
                    valueOrDefault(config.trustStoreType(), "PKCS12"));
            if (config.trustStorePassword() != null) {
                ssl.setProperty("com.ibm.ssl.trustStorePassword", config.trustStorePassword());
            }
            ssl.setProperty("com.ibm.ssl.protocol", "TLSv1.2");
            options.setSSLProperties(ssl);
        }
        if (config.username() != null && !config.username().isBlank()) {
            options.setUserName(config.username());
        }
        if (config.password() != null && !config.password().isBlank()) {
            options.setPassword(config.password().toCharArray());
        }

        DefaultMqttPahoClientFactory factory = new DefaultMqttPahoClientFactory();
        factory.setConnectionOptions(options);
        return factory;
    }

    @Bean
    public IntegrationFlow trackingMqttInboundFlow(
            MqttConfig config,
            MqttPahoClientFactory trackingMqttClientFactory,
            MqttTelemetryListener listener) {
        MqttPahoMessageDrivenChannelAdapter adapter = new MqttPahoMessageDrivenChannelAdapter(
                valueOrDefault(config.clientId(), DEFAULT_CLIENT_ID),
                trackingMqttClientFactory,
                topics(config.topic()));
        adapter.setCompletionTimeout(config.completionTimeoutMillis() == null ? 5000L : config.completionTimeoutMillis());
        adapter.setConverter(new DefaultPahoMessageConverter());
        adapter.setQos(config.qos() == null ? 1 : config.qos());

        return IntegrationFlow.from(adapter)
                .handle(String.class, (payload, headers) -> {
                    Object topic = headers.get(MqttHeaders.RECEIVED_TOPIC);
                    listener.handleMessage(topic == null ? null : topic.toString(), payload);
                    return null;
                })
                .get();
    }

    private static String valueOrDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private static String[] topics(String configured) {
        String value = valueOrDefault(configured, DEFAULT_TOPIC + ",ventourkids/tracking/devices/+/telemetry");
        return java.util.Arrays.stream(value.split(","))
                .map(String::trim)
                .filter(topic -> !topic.isBlank())
                .toArray(String[]::new);
    }
}
