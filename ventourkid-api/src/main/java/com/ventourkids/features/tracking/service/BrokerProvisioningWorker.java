package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.repository.GpsDeviceCredentialRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@ConditionalOnProperty(prefix = "ventourkids.tracking.broker-provisioning", name = "enabled", havingValue = "true")
public class BrokerProvisioningWorker {
    private final MosquittoDynamicSecurityClient brokerClient;
    private final GpsDeviceCredentialRepository credentialRepository;
    private final BrokerProvisioningTransactionService transactionService;

    public BrokerProvisioningWorker(
            MosquittoDynamicSecurityClient brokerClient,
            GpsDeviceCredentialRepository credentialRepository,
            BrokerProvisioningTransactionService transactionService) {
        this.brokerClient = brokerClient;
        this.credentialRepository = credentialRepository;
        this.transactionService = transactionService;
    }

    @Scheduled(fixedDelayString = "${ventourkids.tracking.broker-provisioning.retry-delay:5s}")
    public void synchronizePendingCredentials() {
        if (!brokerClient.isEnabled()) {
            return;
        }
        List<UUID> pendingIds = credentialRepository
                .findPendingBrokerSync(List.of("PENDING", "FAILED"), Instant.now(), PageRequest.of(0, 20))
                .stream()
                .map(credential -> credential.getId())
                .toList();
        pendingIds.forEach(transactionService::synchronize);
    }
}
