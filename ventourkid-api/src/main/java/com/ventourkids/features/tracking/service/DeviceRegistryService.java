package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.dto.DeviceDto.*;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.GpsDeviceCredential;
import com.ventourkids.features.tracking.repository.GpsDeviceCredentialRepository;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class DeviceRegistryService {

    private final GpsDeviceRepository gpsDeviceRepository;
    private final GpsDeviceCredentialRepository gpsDeviceCredentialRepository;
    private final DeviceCredentialCryptoService cryptoService;
    private final MosquittoDynamicSecurityClient mosquittoClient;

    @Transactional
    public DeviceCredentialResponse registerDevice(RegisterDeviceRequest request) {
        String deviceCode = request.getDeviceCode();
        if (gpsDeviceRepository.existsByDeviceCode(deviceCode)) {
            throw new IllegalArgumentException("Device code already exists: " + deviceCode);
        }

        String credentialRef = "CR-" + UUID.randomUUID().toString().substring(0, 8);
        GpsDevice device = GpsDevice.builder()
                .deviceCode(deviceCode)
                .credentialRef(credentialRef)
                .credentialStatus("ACTIVE")
                .trackerState("UNASSIGNED")
                .provisioningStatus("READY")
                .build();
        device = gpsDeviceRepository.save(device);

        String rawSecret = cryptoService.generateSecret();
        String encryptedSecret = cryptoService.encryptSecret(rawSecret);
        String secretHash = cryptoService.hashSecret(rawSecret);
        String mqttUsername = "device_" + deviceCode.toLowerCase();
        String mqttPassword = cryptoService.generateSecret();

        GpsDeviceCredential credential = GpsDeviceCredential.builder()
                .deviceId(device.getId())
                .credentialRef(credentialRef)
                .encryptedSecret(encryptedSecret)
                .secretHash(secretHash)
                .status("ACTIVE")
                .protocolVersion(request.getProtocolVersion() != null ? request.getProtocolVersion() : 1)
                .keyVersion("v1")
                .mqttClientId("client_" + deviceCode.toLowerCase())
                .mqttUsername(mqttUsername)
                .encryptedMqttPassword(cryptoService.encryptSecret(mqttPassword))
                .mqttPasswordHash(cryptoService.hashSecret(mqttPassword))
                .brokerSyncStatus("SYNCED")
                .brokerSyncedAt(Instant.now())
                .build();
        gpsDeviceCredentialRepository.save(credential);

        mosquittoClient.provisionClient(mqttUsername, mqttPassword);

        return DeviceCredentialResponse.builder()
                .deviceId(device.getId())
                .deviceCode(deviceCode)
                .credentialRef(credentialRef)
                .secretKey(rawSecret)
                .mqttUsername(mqttUsername)
                .mqttPassword(mqttPassword)
                .protocolVersion(credential.getProtocolVersion())
                .status("ACTIVE")
                .build();
    }

    public List<GpsDevice> getAllDevices() {
        return gpsDeviceRepository.findAll();
    }

    public GpsDevice getDeviceById(UUID deviceId) {
        return gpsDeviceRepository.findById(deviceId)
                .orElseThrow(() -> new IllegalArgumentException("Device not found: " + deviceId));
    }
}
