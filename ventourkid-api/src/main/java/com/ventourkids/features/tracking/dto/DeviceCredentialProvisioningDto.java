package com.ventourkids.features.tracking.dto;

public record DeviceCredentialProvisioningDto(
        String credentialRef,
        String secret,
        String mqttTopic,
        String qrPayload,
        String qrCodeDataUri) {
}
