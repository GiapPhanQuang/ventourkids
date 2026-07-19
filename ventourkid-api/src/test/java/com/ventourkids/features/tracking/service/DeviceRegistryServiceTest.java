package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.dto.DeviceProvisioningResponse;
import com.ventourkids.features.tracking.dto.DeviceRegistrationRequest;
import com.ventourkids.features.tracking.entity.DeviceCredentialStatus;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.GpsDeviceCredential;
import com.ventourkids.features.tracking.repository.GpsDeviceCredentialRepository;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

class DeviceRegistryServiceTest {
    private GpsDeviceRepository gpsDeviceRepository;
    private GpsDeviceCredentialRepository credentialRepository;
    private DeviceCredentialCryptoService cryptoService;
    private DeviceRegistryService registryService;

    @BeforeEach
    void setUp() {
        gpsDeviceRepository = mock(GpsDeviceRepository.class);
        credentialRepository = mock(GpsDeviceCredentialRepository.class);
        cryptoService = new DeviceCredentialCryptoService(testKey());
        registryService = new DeviceRegistryService(
                gpsDeviceRepository,
                credentialRepository,
                new DeviceCredentialGenerator(),
                cryptoService,
                mock(TrackingAuditPersistenceService.class));

        when(gpsDeviceRepository.save(any(GpsDevice.class))).thenAnswer(invocation -> {
            GpsDevice device = invocation.getArgument(0);
            if (device.getId() == null) {
                device.setId(UUID.randomUUID());
            }
            return device;
        });
        when(credentialRepository.save(any(GpsDeviceCredential.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void registerGeneratesEncryptedCredentialAndReturnsSecretOnce() {
        DeviceProvisioningResponse response = registryService.register(new DeviceRegistrationRequest("VTK-GPS-001"));

        ArgumentCaptor<GpsDeviceCredential> captor = ArgumentCaptor.forClass(GpsDeviceCredential.class);
        verify(credentialRepository, times(2)).save(captor.capture());
        GpsDeviceCredential savedCredential = captor.getAllValues().get(1);

        assertThat(response.device().deviceCode()).isEqualTo("VTK-GPS-001");
        assertThat(response.device().credentialRef()).isEqualTo(response.provisioning().credentialRef());
        assertThat(response.provisioning().secret()).isNotBlank();
        assertThat(response.provisioning().protocolVersion()).isEqualTo(2);
        assertThat(response.provisioning().mqttTopic()).isEqualTo("ventourkids/v1/devices/VTK-GPS-001/telemetry");
        assertThat(response.provisioning().mqttPassword()).isNotEqualTo(response.provisioning().secret());
        assertThat(savedCredential.getRevealedAt()).isNotNull();
        assertThat(savedCredential.getStatus()).isEqualTo(DeviceCredentialStatus.ACTIVE);
        assertThat(savedCredential.getCredentialRef()).isEqualTo(response.provisioning().credentialRef());
        assertThat(savedCredential.getEncryptedSecret()).doesNotContain(response.provisioning().secret());
        assertThat(cryptoService.decrypt(savedCredential.getEncryptedSecret())).isEqualTo(response.provisioning().secret());
        assertThat(savedCredential.getSecretHash()).isNotEqualTo(response.provisioning().secret());
    }

    @Test
    void registerRejectsDuplicateDeviceCode() {
        GpsDevice existing = new GpsDevice();
        existing.setDeviceCode("VTK-GPS-001");
        when(gpsDeviceRepository.findByDeviceCode("VTK-GPS-001")).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> registryService.register(new DeviceRegistrationRequest("VTK-GPS-001")))
                .isInstanceOfSatisfying(AppException.class, exception ->
                        assertThat(exception.getCode()).isEqualTo(TrackingErrorCodes.DEVICE_ALREADY_REGISTERED));
    }

    @Test
    void rotateCredentialMarksOldActiveCredentialRotatedAndReturnsNewSecret() {
        GpsDevice device = new GpsDevice();
        device.setId(UUID.randomUUID());
        device.setDeviceCode("VTK-GPS-001");
        device.setCredentialRef("gps-device-cred:old");
        device.setCredentialStatus(DeviceCredentialStatus.ACTIVE);
        GpsDeviceCredential oldCredential = new GpsDeviceCredential();
        oldCredential.setDevice(device);
        oldCredential.setCredentialRef("gps-device-cred:old");
        oldCredential.setStatus(DeviceCredentialStatus.ACTIVE);

        when(gpsDeviceRepository.findByDeviceCode("VTK-GPS-001")).thenReturn(Optional.of(device));
        when(credentialRepository.findByDeviceAndStatus(device, DeviceCredentialStatus.ACTIVE)).thenReturn(List.of(oldCredential));

        DeviceProvisioningResponse response = registryService.rotateCredential("VTK-GPS-001");

        ArgumentCaptor<GpsDeviceCredential> captor = ArgumentCaptor.forClass(GpsDeviceCredential.class);
        InOrder credentialOrder = inOrder(credentialRepository);
        credentialOrder.verify(credentialRepository).save(oldCredential);
        credentialOrder.verify(credentialRepository).flush();
        credentialOrder.verify(credentialRepository, times(2)).save(captor.capture());
        GpsDeviceCredential newCredential = captor.getAllValues().get(1);

        assertThat(oldCredential.getStatus()).isEqualTo(DeviceCredentialStatus.ROTATED);
        assertThat(oldCredential.getRotatedAt()).isNotNull();
        assertThat(device.getCredentialRef()).isEqualTo(response.provisioning().credentialRef());
        assertThat(response.provisioning().credentialRef()).isNotEqualTo("gps-device-cred:old");
        assertThat(newCredential.getStatus()).isEqualTo(DeviceCredentialStatus.ACTIVE);
        assertThat(cryptoService.decrypt(newCredential.getEncryptedSecret())).isEqualTo(response.provisioning().secret());
    }

    private String testKey() {
        byte[] key = new byte[32];
        Arrays.fill(key, (byte) 7);
        return Base64.getEncoder().encodeToString(key);
    }
}
