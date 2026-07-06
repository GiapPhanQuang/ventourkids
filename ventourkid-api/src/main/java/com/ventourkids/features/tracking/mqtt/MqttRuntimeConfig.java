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
    private static final String DEFAULT_TOPIC = "ventourkids/tracking/devices/+/telemetry";
    private static final String DEFAULT_CLIENT_ID = "ventourkids-api-tracking-ingestion";

    @Bean
    public MqttPahoClientFactory trackingMqttClientFactory(MqttConfig config) {
        MqttConnectOptions options = new MqttConnectOptions();
        options.setServerURIs(new String[] { config.brokerUrl() });
        options.setAutomaticReconnect(true);
        options.setCleanSession(true);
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
                valueOrDefault(config.topic(), DEFAULT_TOPIC));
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
}
