package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DeviceQrCodeServiceTest {
    private final DeviceQrCodeService service = new DeviceQrCodeService();

    @Test
    void signedV2QrRoundTripsDeviceCode() {
        String payload = service.payloadFor("GPS-0001");

        assertThat(service.verifiedDeviceCodeFrom(payload)).isEqualTo("GPS-0001");
    }

    @Test
    void replacementRejectsRawAndLegacyDeviceCodes() {
        assertThatThrownBy(() -> service.verifiedDeviceCodeFrom("GPS-0001"))
                .isInstanceOf(AppException.class)
                .extracting("code")
                .isEqualTo(TrackingErrorCodes.QR_DEVICE_CODE_INVALID);

        assertThatThrownBy(() -> service.verifiedDeviceCodeFrom(
                "ventourkids:gps-device:v1:GPS-0001"))
                .isInstanceOf(AppException.class)
                .extracting("code")
                .isEqualTo(TrackingErrorCodes.QR_DEVICE_CODE_INVALID);
    }

    @Test
    void replacementRejectsTamperedQr() {
        String payload = service.payloadFor("GPS-0001");
        char replacement = payload.endsWith("A") ? 'B' : 'A';
        String tampered = payload.substring(0, payload.length() - 1) + replacement;

        assertThatThrownBy(() -> service.verifiedDeviceCodeFrom(tampered))
                .isInstanceOf(AppException.class)
                .extracting("code")
                .isEqualTo(TrackingErrorCodes.QR_DEVICE_CODE_INVALID);
    }
}
