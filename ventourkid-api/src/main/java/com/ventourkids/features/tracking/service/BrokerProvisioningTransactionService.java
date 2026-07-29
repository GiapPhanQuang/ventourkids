package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.GpsDeviceCredential;
import com.ventourkids.features.tracking.repository.GpsDeviceCredentialRepository;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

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
        GpsDeviceCredential credential = credentialRepository.findById(credentialId).orElse(null);
        if (credential == null) {
            return;
        }
        String syncStatus = credential.getBrokerSyncStatus();
        if (!"PENDING".equalsIgnoreCase(syncStatus) && !"FAILED".equalsIgnoreCase(syncStatus)) {
            return;
        }
        if (credential.getBrokerSyncNextAttemptAt() != null
                && credential.getBrokerSyncNextAttemptAt().isAfter(Instant.now())) {
            return;
        }

        GpsDevice device = deviceRepository.findById(credential.getDeviceId()).orElse(null);
        if (device == null) {
            return;
        }

        try {
            if ("ACTIVE".equalsIgnoreCase(credential.getStatus())) {
                String mqttPassword = cryptoService.decryptSecret(credential.getEncryptedMqttPassword());
                brokerClient.provision(
                        credential.getMqttUsername(),
                        mqttPassword,
                        credential.getMqttClientId() != null ? credential.getMqttClientId() : credential.getMqttUsername());
                credential.setBrokerSyncStatus("SYNCED");
                device.setProvisioningStatus("READY");
                device.setBrokerSyncError(null);
            } else if ("REVOKED".equalsIgnoreCase(credential.getStatus())) {
                brokerClient.disable(credential.getMqttUsername());
                credential.setBrokerSyncStatus("SYNCED");
                device.setBrokerSyncError(null);
            } else {
                credential.setBrokerSyncStatus("SYNCED");
            }
            credential.setBrokerSyncedAt(Instant.now());
            credential.setBrokerSyncNextAttemptAt(null);
        } catch (RuntimeException exception) {
            int attempts = (credential.getBrokerSyncAttempts() == null ? 0 : credential.getBrokerSyncAttempts()) + 1;
            credential.setBrokerSyncAttempts(attempts);
            credential.setBrokerSyncStatus("FAILED");
            long delaySeconds = Math.min(300, 1L << Math.min(attempts, 8));
            credential.setBrokerSyncNextAttemptAt(Instant.now().plus(Duration.ofSeconds(delaySeconds)));
            String safeError = safeError(exception);
            device.setBrokerSyncError(safeError);
            if ("ACTIVE".equalsIgnoreCase(credential.getStatus())) {
                device.setProvisioningStatus("BROKER_SYNC_FAILED");
            }
            log.warn("GPS broker synchronization failed for device {}: {}", device.getDeviceCode(), safeError);
        }
        credentialRepository.save(credential);
        deviceRepository.save(device);
    }

    private String safeError(RuntimeException exception) {
        StringBuilder detail = new StringBuilder();
        Throwable current = exception;
        while (current != null) {
            String message = current.getMessage();
            if (message != null && !message.isBlank()) {
                if (detail.length() > 0) {
                    detail.append(" | cause: ");
                }
                detail.append(message.replaceAll("[\\r\\n\\t]+", " ").trim());
            } else if (detail.length() == 0) {
                detail.append(current.getClass().getSimpleName());
            }
            current = current.getCause();
        }
        String normalized = detail.toString();
        return normalized.substring(0, Math.min(normalized.length(), 500));
    }
}
