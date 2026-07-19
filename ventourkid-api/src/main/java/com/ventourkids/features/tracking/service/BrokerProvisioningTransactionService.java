package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.entity.BrokerSyncStatus;
import com.ventourkids.features.tracking.entity.DeviceCredentialStatus;
import com.ventourkids.features.tracking.entity.DeviceProvisioningStatus;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.GpsDeviceCredential;
import com.ventourkids.features.tracking.repository.GpsDeviceCredentialRepository;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;
import java.time.Duration;
import java.time.Instant;

@Service
public class BrokerProvisioningTransactionService {
    private static final Logger log = LoggerFactory.getLogger(BrokerProvisioningTransactionService.class);
    private final GpsDeviceCredentialRepository credentialRepository;
    private final GpsDeviceRepository deviceRepository;
    private final DeviceCredentialCryptoService cryptoService;
    private final MosquittoDynamicSecurityClient brokerClient;

    public BrokerProvisioningTransactionService(
            GpsDeviceCredentialRepository credentialRepository,
            GpsDeviceRepository deviceRepository,
            DeviceCredentialCryptoService cryptoService,
            MosquittoDynamicSecurityClient brokerClient) {
        this.credentialRepository = credentialRepository;
        this.deviceRepository = deviceRepository;
        this.cryptoService = cryptoService;
        this.brokerClient = brokerClient;
    }

    @Transactional
    public void synchronize(UUID credentialId) {
        GpsDeviceCredential credential = credentialRepository.findLockedById(credentialId).orElse(null);
        if (credential == null
                || (credential.getBrokerSyncStatus() != BrokerSyncStatus.PENDING
                && credential.getBrokerSyncStatus() != BrokerSyncStatus.FAILED)
                || (credential.getBrokerSyncNextAttemptAt() != null
                && credential.getBrokerSyncNextAttemptAt().isAfter(Instant.now()))) {
            return;
        }
        GpsDevice device = credential.getDevice();
        try {
            if (credential.getStatus() == DeviceCredentialStatus.ACTIVE) {
                brokerClient.provision(
                        credential.getMqttUsername(),
                        cryptoService.decrypt(credential.getEncryptedMqttPassword()),
                        credential.getMqttClientId());
                credential.setBrokerSyncStatus(BrokerSyncStatus.SYNCED);
                device.setProvisioningStatus(DeviceProvisioningStatus.READY);
                device.setBrokerSyncError(null);
            } else if (credential.getStatus() == DeviceCredentialStatus.REVOKED) {
                brokerClient.disable(credential.getMqttUsername());
                credential.setBrokerSyncStatus(BrokerSyncStatus.SYNCED);
                device.setBrokerSyncError(null);
            } else {
                // A credential rotated before its queued broker job ran no longer owns the broker login.
                credential.setBrokerSyncStatus(BrokerSyncStatus.SYNCED);
            }
            credential.setBrokerSyncedAt(Instant.now());
            credential.setBrokerSyncNextAttemptAt(null);
        } catch (RuntimeException exception) {
            int attempts = credential.getBrokerSyncAttempts() + 1;
            credential.setBrokerSyncAttempts(attempts);
            credential.setBrokerSyncStatus(BrokerSyncStatus.FAILED);
            long delaySeconds = Math.min(300, 1L << Math.min(attempts, 8));
            credential.setBrokerSyncNextAttemptAt(Instant.now().plus(Duration.ofSeconds(delaySeconds)));
            String safeError = safeError(exception);
            device.setBrokerSyncError(safeError);
            if (credential.getStatus() == DeviceCredentialStatus.ACTIVE) {
                device.setProvisioningStatus(DeviceProvisioningStatus.BROKER_SYNC_FAILED);
            }
            log.warn("GPS broker synchronization failed for device {}: {}",
                    device.getDeviceCode(), safeError);
        }
        credentialRepository.save(credential);
        deviceRepository.save(device);
    }

    private String safeError(RuntimeException exception) {
        String message = exception.getMessage();
        if (message == null || message.isBlank()) {
            return exception.getClass().getSimpleName();
        }
        String normalized = message.replaceAll("[\\r\\n\\t]+", " ").trim();
        return normalized.substring(0, Math.min(normalized.length(), 500));
    }
}
