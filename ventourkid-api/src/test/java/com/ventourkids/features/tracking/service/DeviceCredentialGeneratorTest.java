package com.ventourkids.features.tracking.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DeviceCredentialGeneratorTest {
    @Test
    void generatesUniqueCredentialRefAndBase64UrlSecret() {
        DeviceCredentialGenerator generator = new DeviceCredentialGenerator();

        DeviceCredentialGenerator.GeneratedDeviceCredential first = generator.generate();
        DeviceCredentialGenerator.GeneratedDeviceCredential second = generator.generate();

        assertThat(first.credentialRef()).startsWith("gps-device-cred:");
        assertThat(second.credentialRef()).startsWith("gps-device-cred:");
        assertThat(first.credentialRef()).isNotEqualTo(second.credentialRef());
        assertThat(first.secret()).matches("[A-Za-z0-9_-]{43}");
        assertThat(first.secretHash()).isNotBlank();
        assertThat(first.secretHash()).isNotEqualTo(first.secret());
    }
}
