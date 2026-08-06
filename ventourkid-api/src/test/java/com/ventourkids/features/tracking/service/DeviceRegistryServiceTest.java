package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.config.BrokerProvisioningProperties;
import com.ventourkids.features.tracking.dto.DeviceDto.DeviceProvisioningResult;
import com.ventourkids.features.tracking.dto.DeviceDto.RegisterDeviceRequest;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.GpsDeviceCredential;
import com.ventourkids.features.tracking.repository.GpsDeviceCredentialRepository;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link DeviceRegistryService} — đăng ký/cấp lại/thu hồi thiết bị GPS và credential MQTT;
 * khi broker bật thì đồng bộ ngay, khi tắt thì trả bundle luôn.
 */
@ExtendWith(MockitoExtension.class)
class DeviceRegistryServiceTest {

    @Mock
    private GpsDeviceRepository gpsDeviceRepository;
    @Mock
    private GpsDeviceCredentialRepository gpsDeviceCredentialRepository;
    @Mock
    private DeviceCredentialCryptoService cryptoService;
    @Mock
    private MosquittoDynamicSecurityClient mosquittoClient;
    @Mock
    private BrokerProvisioningTransactionService brokerProvisioningTransactionService;
    @Mock
    private BrokerProvisioningProperties brokerProvisioningProperties;
    @Mock
    private DeviceQrCodeService deviceQrCodeService;

    private DeviceRegistryService service;

    private final UUID deviceId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new DeviceRegistryService(
                gpsDeviceRepository, gpsDeviceCredentialRepository, cryptoService,
                mosquittoClient, brokerProvisioningTransactionService,
                brokerProvisioningProperties, deviceQrCodeService);
    }

    @Test
    void registerRejectsDuplicateDeviceCode() {
        when(gpsDeviceRepository.existsByDeviceCode("GPS-1")).thenReturn(true);
        RegisterDeviceRequest req = RegisterDeviceRequest.builder().deviceCode("GPS-1").build();

        assertThatThrownBy(() -> service.registerDevice(req))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("already exists");
        verify(gpsDeviceRepository, never()).save(any());
    }

    @Test
    void registerWithBrokerDisabledMarksReadyAndReturnsBundle() {
        when(gpsDeviceRepository.existsByDeviceCode("GPS-1")).thenReturn(false);
        when(mosquittoClient.isEnabled()).thenReturn(false);
        when(gpsDeviceRepository.save(any(GpsDevice.class))).thenAnswer(invocation -> {
            GpsDevice device = invocation.getArgument(0);
            device.setId(deviceId);
            return device;
        });
        when(gpsDeviceCredentialRepository.save(any(GpsDeviceCredential.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(cryptoService.generateSecret()).thenReturn("raw");
        when(cryptoService.encryptSecret(any())).thenReturn("enc");
        when(cryptoService.hashSecret(any())).thenReturn("hash");
        when(cryptoService.decryptSecret("enc")).thenReturn("decrypted");
        when(brokerProvisioningProperties.getBrokerUrl()).thenReturn("tcp://broker:1883");
        when(deviceQrCodeService.generateQrDataUri(any())).thenReturn("data:image/png;base64,xx");

        RegisterDeviceRequest req = RegisterDeviceRequest.builder().deviceCode("GPS-1").build();
        DeviceProvisioningResult result = service.registerDevice(req);

        assertThat(result.getDevice().getProvisioningStatus()).isEqualTo("READY");
        assertThat(result.getProvisioning()).isNotNull();
        assertThat(result.getProvisioning().getMqttUsername()).isEqualTo("device_gps-1");
        assertThat(result.getProvisioning().getMqttPassword()).isEqualTo("decrypted");
        verify(brokerProvisioningTransactionService, never()).synchronize(any());
    }

    @Test
    void registerWithBrokerEnabledSynchronizesAndHidesBundle() {
        when(gpsDeviceRepository.existsByDeviceCode("GPS-1")).thenReturn(false);
        when(mosquittoClient.isEnabled()).thenReturn(true);
        when(gpsDeviceRepository.save(any(GpsDevice.class))).thenAnswer(invocation -> {
            GpsDevice device = invocation.getArgument(0);
            device.setId(deviceId);
            return device;
        });
        when(gpsDeviceCredentialRepository.save(any(GpsDeviceCredential.class)))
                .thenAnswer(invocation -> {
                    GpsDeviceCredential credential = invocation.getArgument(0);
                    credential.setId(UUID.randomUUID());
                    return credential;
                });
        when(cryptoService.generateSecret()).thenReturn("raw");
        when(cryptoService.encryptSecret(any())).thenReturn("enc");
        when(cryptoService.hashSecret(any())).thenReturn("hash");

        RegisterDeviceRequest req = RegisterDeviceRequest.builder().deviceCode("GPS-1").build();
        DeviceProvisioningResult result = service.registerDevice(req);

        assertThat(result.getDevice().getProvisioningStatus()).isEqualTo("PROVISIONING");
        assertThat(result.getProvisioning()).isNull();
        verify(brokerProvisioningTransactionService).synchronize(any());
    }

    @Test
    void revealBundleRejectsWhenNotReady() {
        GpsDevice device = new GpsDevice();
        device.setId(deviceId);
        device.setDeviceCode("GPS-1");
        device.setProvisioningStatus("PROVISIONING");
        when(gpsDeviceRepository.findByDeviceCode("GPS-1")).thenReturn(Optional.of(device));

        assertThatThrownBy(() -> service.revealProvisioningBundle("GPS-1"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("not READY");
    }

    @Test
    void getDeviceByCodeThrowsWhenMissing() {
        when(gpsDeviceRepository.findByDeviceCode("GPS-X")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getDeviceByCode("GPS-X"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Device not found");
    }

    @Test
    void revokeDeviceMarksDeviceAndCredentialsRevoked() {
        GpsDevice device = new GpsDevice();
        device.setId(deviceId);
        device.setDeviceCode("GPS-1");
        GpsDeviceCredential credential = new GpsDeviceCredential();
        credential.setDeviceId(deviceId);
        credential.setStatus("ACTIVE");
        credential.setMqttUsername("device_gps-1");
        when(gpsDeviceRepository.findByDeviceCode("GPS-1")).thenReturn(Optional.of(device));
        when(gpsDeviceRepository.save(any(GpsDevice.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(gpsDeviceCredentialRepository.findByDeviceId(deviceId)).thenReturn(List.of(credential));
        when(mosquittoClient.isEnabled()).thenReturn(false);

        GpsDevice result = service.revokeDevice("GPS-1");

        assertThat(result.getProvisioningStatus()).isEqualTo("REVOKED");
        assertThat(result.getCredentialStatus()).isEqualTo("REVOKED");
        assertThat(credential.getStatus()).isEqualTo("REVOKED");
        assertThat(credential.getBrokerSyncStatus()).isEqualTo("NOT_REQUIRED");
        verify(brokerProvisioningTransactionService, never()).synchronize(any());
        verify(gpsDeviceCredentialRepository).save(credential);
    }
}
