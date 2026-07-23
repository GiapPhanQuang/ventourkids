package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class DeviceQrCodeService {

    private final GpsDeviceRepository gpsDeviceRepository;
    private final DeviceCredentialCryptoService cryptoService;

    public String generateQrToken(UUID deviceId) {
        GpsDevice device = gpsDeviceRepository.findById(deviceId)
                .orElseThrow(() -> new IllegalArgumentException("Device not found: " + deviceId));
        String raw = device.getDeviceCode() + ":" + System.currentTimeMillis();
        return cryptoService.encryptSecret(raw);
    }

    public Optional<GpsDevice> parseAndValidateQrToken(String token) {
        try {
            String decrypted = cryptoService.decryptSecret(token);
            String[] parts = decrypted.split(":");
            if (parts.length < 1) return Optional.empty();
            String deviceCode = parts[0];
            return gpsDeviceRepository.findByDeviceCode(deviceCode);
        } catch (Exception e) {
            return Optional.empty();
        }
    }
}
