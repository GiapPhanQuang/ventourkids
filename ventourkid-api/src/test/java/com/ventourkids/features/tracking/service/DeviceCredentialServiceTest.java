package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.entity.DeviceCredentialStatus;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.GpsDeviceCredential;
import com.ventourkids.features.tracking.repository.GpsDeviceCredentialRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DeviceCredentialServiceTest {
    private GpsDeviceCredentialRepository credentialRepository;
    private DeviceCredentialCryptoService cryptoService;
    private DeviceCredentialService credentialService;

    @BeforeEach
    void setUp() {
        credentialRepository = mock(GpsDeviceCredentialRepository.class);
        cryptoService = new DeviceCredentialCryptoService(testKey());
        credentialService = new DeviceCredentialService(credentialRepository, cryptoService);
    }

    @Test
    void decryptsActiveCredentialForDevice() {
        GpsDevice device = device("VTK-GPS-001", "gps-device-cred:test");
        GpsDeviceCredential credential = credential(device, "gps-device-cred:test", "plain-device-secret");
        when(credentialRepository.findByCredentialRefAndStatus("gps-device-cred:test", DeviceCredentialStatus.ACTIVE))
                .thenReturn(Optional.of(credential));

        assertThat(credentialService.resolveActiveCredential(device)).isEqualTo("plain-device-secret");
    }

    @Test
    void rejectsDeviceWithInactiveCredentialStatus() {
        GpsDevice device = device("VTK-GPS-001", "gps-device-cred:test");
        device.setCredentialStatus(DeviceCredentialStatus.REVOKED);

        assertThatThrownBy(() -> credentialService.resolveActiveCredential(device))
                .isInstanceOfSatisfying(AppException.class, exception ->
                        assertThat(exception.getCode()).isEqualTo(TrackingErrorCodes.INVALID_DEVICE_CREDENTIAL));
    }

    @Test
    void rejectsMissingActiveCredentialRow() {
        GpsDevice device = device("VTK-GPS-001", "gps-device-cred:test");
        when(credentialRepository.findByCredentialRefAndStatus("gps-device-cred:test", DeviceCredentialStatus.ACTIVE))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> credentialService.resolveActiveCredential(device))
                .isInstanceOfSatisfying(AppException.class, exception ->
                        assertThat(exception.getCode()).isEqualTo(TrackingErrorCodes.INVALID_DEVICE_CREDENTIAL));
    }

    @Test
    void rejectsCredentialOwnedByDifferentDevice() {
        GpsDevice device = device("VTK-GPS-001", "gps-device-cred:test");
        GpsDevice other = device("VTK-GPS-002", "gps-device-cred:test");
        GpsDeviceCredential credential = credential(other, "gps-device-cred:test", "plain-device-secret");
        when(credentialRepository.findByCredentialRefAndStatus("gps-device-cred:test", DeviceCredentialStatus.ACTIVE))
                .thenReturn(Optional.of(credential));

        assertThatThrownBy(() -> credentialService.resolveActiveCredential(device))
                .isInstanceOfSatisfying(AppException.class, exception ->
                        assertThat(exception.getCode()).isEqualTo(TrackingErrorCodes.INVALID_DEVICE_CREDENTIAL));
    }

    private GpsDevice device(String deviceCode, String credentialRef) {
        GpsDevice device = new GpsDevice();
        device.setId(UUID.randomUUID());
        device.setDeviceCode(deviceCode);
        device.setCredentialRef(credentialRef);
        device.setCredentialStatus(DeviceCredentialStatus.ACTIVE);
        return device;
    }

    private GpsDeviceCredential credential(GpsDevice device, String credentialRef, String plainSecret) {
        GpsDeviceCredential credential = new GpsDeviceCredential();
        credential.setDevice(device);
        credential.setCredentialRef(credentialRef);
        credential.setStatus(DeviceCredentialStatus.ACTIVE);
        credential.setEncryptedSecret(cryptoService.encrypt(plainSecret));
        credential.setSecretHash("hash");
        return credential;
    }

    private String testKey() {
        byte[] key = new byte[32];
        Arrays.fill(key, (byte) 7);
        return Base64.getEncoder().encodeToString(key);
    }
}
