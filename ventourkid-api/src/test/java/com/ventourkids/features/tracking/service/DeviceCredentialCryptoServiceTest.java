package com.ventourkids.features.tracking.service;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DeviceCredentialCryptoServiceTest {
    @Test
    void encryptDecryptRoundTrip() {
        DeviceCredentialCryptoService service = new DeviceCredentialCryptoService(key(7, 32));

        String encrypted = service.encrypt("plain-device-secret");

        assertThat(encrypted).startsWith("v1:");
        assertThat(encrypted).doesNotContain("plain-device-secret");
        assertThat(service.decrypt(encrypted)).isEqualTo("plain-device-secret");
    }

    @Test
    void encryptingSameSecretTwiceUsesDifferentIv() {
        DeviceCredentialCryptoService service = new DeviceCredentialCryptoService(key(7, 32));

        String first = service.encrypt("plain-device-secret");
        String second = service.encrypt("plain-device-secret");

        assertThat(first).isNotEqualTo(second);
        assertThat(service.decrypt(first)).isEqualTo(service.decrypt(second));
    }

    @Test
    void missingKeyFailsClearly() {
        DeviceCredentialCryptoService service = new DeviceCredentialCryptoService("");

        assertThatThrownBy(() -> service.encrypt("plain-device-secret"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("APP_ENCRYPTION_KEY");
    }

    @Test
    void wrongKeyLengthFailsClearly() {
        DeviceCredentialCryptoService service = new DeviceCredentialCryptoService(key(7, 16));

        assertThatThrownBy(() -> service.encrypt("plain-device-secret"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 bytes");
    }

    @Test
    void invalidEncryptedFormatFailsClearly() {
        DeviceCredentialCryptoService service = new DeviceCredentialCryptoService(key(7, 32));

        assertThatThrownBy(() -> service.decrypt("not-a-v1-secret"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("invalid format");
    }

    @Test
    void decryptWithWrongKeyFails() {
        DeviceCredentialCryptoService writer = new DeviceCredentialCryptoService(key(7, 32));
        DeviceCredentialCryptoService reader = new DeviceCredentialCryptoService(key(8, 32));
        String encrypted = writer.encrypt("plain-device-secret");

        assertThatThrownBy(() -> reader.decrypt(encrypted))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Unable to decrypt");
    }

    private String key(int fill, int size) {
        byte[] bytes = new byte[size];
        Arrays.fill(bytes, (byte) fill);
        return Base64.getEncoder().encodeToString(bytes);
    }
}
