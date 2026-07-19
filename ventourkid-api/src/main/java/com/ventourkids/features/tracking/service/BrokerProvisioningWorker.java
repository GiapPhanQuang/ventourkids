package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.entity.BrokerSyncStatus;
import com.ventourkids.features.tracking.repository.GpsDeviceCredentialRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;
import java.time.Instant;

@Service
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
                .findTop20ByBrokerSyncStatusInAndBrokerSyncNextAttemptAtLessThanEqualOrderByCreatedAtAsc(
                        List.of(BrokerSyncStatus.PENDING, BrokerSyncStatus.FAILED), Instant.now())
                .stream()
                .map(credential -> credential.getId())
                .toList();
        pendingIds.forEach(transactionService::synchronize);
    }
}
