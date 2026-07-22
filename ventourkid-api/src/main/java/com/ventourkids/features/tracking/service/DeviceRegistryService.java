package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.dto.DeviceDto.*;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.GpsDeviceCredential;
import com.ventourkids.features.tracking.repository.GpsDeviceCredentialRepository;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class DeviceRegistryService {

    private final GpsDeviceRepository gpsDeviceRepository;
    private final GpsDeviceCredentialRepository gpsDeviceCredentialRepository;
    private final DeviceCredentialCryptoService cryptoService;
    private final MosquittoDynamicSecurityClient mosquittoClient;
    private final BrokerProvisioningTransactionService brokerProvisioningTransactionService;

    @Transactional
    public DeviceCredentialResponse registerDevice(RegisterDeviceRequest request) {
        String deviceCode = request.getDeviceCode();
        if (gpsDeviceRepository.existsByDeviceCode(deviceCode)) {
            throw new IllegalArgumentException("Device code already exists: " + deviceCode);
        }

        String credentialRef = "CR-" + UUID.randomUUID().toString().substring(0, 8);
        boolean brokerEnabled = mosquittoClient.isEnabled();
        GpsDevice device = GpsDevice.builder()
                .deviceCode(deviceCode)
                .credentialRef(credentialRef)
                .credentialStatus("ACTIVE")
                .trackerState("UNASSIGNED")
                .provisioningStatus(brokerEnabled ? "PROVISIONING" : "READY")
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
                .brokerSyncStatus(brokerEnabled ? "PENDING" : "NOT_REQUIRED")
                .brokerSyncAttempts(0)
                .brokerSyncNextAttemptAt(Instant.now())
                .build();
        credential = gpsDeviceCredentialRepository.save(credential);

        if (brokerEnabled) {
            try {
                brokerProvisioningTransactionService.synchronize(credential.getId());
            } catch (RuntimeException exception) {
                log.warn("Immediate broker provisioning failed for {}: {}", deviceCode, exception.getMessage());
            }
        }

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

    @Transactional
    public void retryBrokerSync(UUID deviceId) {
        GpsDevice device = getDeviceById(deviceId);
        GpsDeviceCredential credential = gpsDeviceCredentialRepository.findByDeviceIdAndStatus(device.getId(), "ACTIVE")
                .stream()
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No active credential for device"));
        credential.setBrokerSyncStatus("PENDING");
        credential.setBrokerSyncNextAttemptAt(Instant.now());
        gpsDeviceCredentialRepository.save(credential);
        device.setProvisioningStatus("PROVISIONING");
        gpsDeviceRepository.save(device);
        if (mosquittoClient.isEnabled()) {
            brokerProvisioningTransactionService.synchronize(credential.getId());
        }
    }

    @Transactional
    public void revokeDevice(UUID deviceId) {
        GpsDevice device = getDeviceById(deviceId);
        device.setProvisioningStatus("REVOKED");
        device.setCredentialStatus("REVOKED");
        gpsDeviceRepository.save(device);
        List<GpsDeviceCredential> credentials = gpsDeviceCredentialRepository.findByDeviceId(deviceId);
        for (GpsDeviceCredential credential : credentials) {
            credential.setStatus("REVOKED");
            credential.setRevokedAt(Instant.now());
            if (mosquittoClient.isEnabled() && credential.getMqttUsername() != null) {
                credential.setBrokerSyncStatus("PENDING");
                credential.setBrokerSyncNextAttemptAt(Instant.now());
            } else {
                credential.setBrokerSyncStatus("NOT_REQUIRED");
            }
            gpsDeviceCredentialRepository.save(credential);
            if (mosquittoClient.isEnabled()) {
                brokerProvisioningTransactionService.synchronize(credential.getId());
            }
        }
    }

    public List<GpsDevice> getAllDevices() {
        return gpsDeviceRepository.findAll();
    }

    public GpsDevice getDeviceById(UUID deviceId) {
        return gpsDeviceRepository.findById(deviceId)
                .orElseThrow(() -> new IllegalArgumentException("Device not found: " + deviceId));
    }
}
