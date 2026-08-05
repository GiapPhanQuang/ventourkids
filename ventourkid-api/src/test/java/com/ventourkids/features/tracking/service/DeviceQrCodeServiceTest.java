package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link DeviceQrCodeService} — sinh/giải mã QR token thiết bị GPS và resolve scan.
 * Dùng {@link DeviceCredentialCryptoService} THẬT (round-trip mã hoá) + repo mock.
 */
@ExtendWith(MockitoExtension.class)
class DeviceQrCodeServiceTest {

    @Mock
    private GpsDeviceRepository gpsDeviceRepository;

    private final DeviceCredentialCryptoService crypto =
            new DeviceCredentialCryptoService("unit-test-master-secret-2026");

    private DeviceQrCodeService service;

    private GpsDevice device;

    @BeforeEach
    void setUp() {
        service = new DeviceQrCodeService(gpsDeviceRepository, crypto);
        device = GpsDevice.builder().id(UUID.randomUUID()).deviceCode("DEV-1").build();
    }

    @Test
    void generateQrToken_deviceFound_returnsTokenDecryptableToDeviceCode() {
        when(gpsDeviceRepository.findById(device.getId())).thenReturn(Optional.of(device));

        String token = service.generateQrToken(device.getId());

        assertThat(crypto.decryptSecret(token)).startsWith("DEV-1:");
    }

    @Test
    void generateQrToken_deviceNotFound_throws() {
        UUID missing = UUID.randomUUID();
        when(gpsDeviceRepository.findById(missing)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.generateQrToken(missing))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void parseAndValidateQrToken_validToken_returnsDevice() {
        String token = crypto.encryptSecret("DEV-1:cred-1:12345");
        when(gpsDeviceRepository.findByDeviceCode("DEV-1")).thenReturn(Optional.of(device));

        assertThat(service.parseAndValidateQrToken(token)).contains(device);
    }

    @Test
    void parseAndValidateQrToken_garbage_returnsEmpty() {
        assertThat(service.parseAndValidateQrToken("!!!not-a-valid-token!!!")).isEmpty();
    }

    @Test
    void resolveFromScan_plainDeviceCode_matches() {
        when(gpsDeviceRepository.findByDeviceCode("DEV-1")).thenReturn(Optional.of(device));

        assertThat(service.resolveFromScan("DEV-1")).contains(device);
    }

    @Test
    void resolveFromScan_deviceCodeColonRef_stripsAtColon() {
        when(gpsDeviceRepository.findByDeviceCode("DEV-1")).thenReturn(Optional.of(device));

        assertThat(service.resolveFromScan("DEV-1:cred-1")).contains(device);
    }

    @Test
    void resolveFromScan_uppercaseFallback_whenExactMisses() {
        when(gpsDeviceRepository.findByDeviceCode("dev-1")).thenReturn(Optional.empty());
        when(gpsDeviceRepository.findByDeviceCode("DEV-1")).thenReturn(Optional.of(device));

        assertThat(service.resolveFromScan("dev-1")).contains(device);
    }

    @Test
    void resolveFromScan_blank_returnsEmpty() {
        assertThat(service.resolveFromScan("   ")).isEmpty();
        assertThat(service.resolveFromScan(null)).isEmpty();
    }

    @Test
    void generateQrDataUri_returnsPngDataUri() {
        assertThat(service.generateQrDataUri("DEV-1:cred-1"))
                .startsWith("data:image/png;base64,");
    }
}
