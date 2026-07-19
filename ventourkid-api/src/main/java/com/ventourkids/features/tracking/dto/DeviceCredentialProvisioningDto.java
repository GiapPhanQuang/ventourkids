package com.ventourkids.features.tracking.dto;

public record DeviceCredentialProvisioningDto(
        int protocolVersion,
        String credentialRef,
        String secret,
        String mqttBrokerUrl,
        String mqttClientId,
        String mqttUsername,
        String mqttPassword,
        String mqttTopic,
        String httpsEndpoint,
        String qrPayload,
        String qrCodeDataUri) {

    public DeviceCredentialProvisioningDto(
            String credentialRef,
            String secret,
            String mqttTopic,
            String qrPayload,
            String qrCodeDataUri) {
        this(1, credentialRef, secret, null, null, null, null,
                mqttTopic, "/api/v1/tracking/device-telemetry", qrPayload, qrCodeDataUri);
    }
}
