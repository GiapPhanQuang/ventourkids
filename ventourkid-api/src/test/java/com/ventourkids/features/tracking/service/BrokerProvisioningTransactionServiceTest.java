package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.GpsDeviceCredential;
import com.ventourkids.features.tracking.repository.GpsDeviceCredentialRepository;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link BrokerProvisioningTransactionService} — đồng bộ credential MQTT sang broker
 * Mosquitto: chỉ xử lý PENDING/FAILED, provision khi ACTIVE, disable khi REVOKED, backoff khi lỗi.
 */
@ExtendWith(MockitoExtension.class)
class BrokerProvisioningTransactionServiceTest {

    @Mock
    private GpsDeviceCredentialRepository credentialRepository;
    @Mock
    private GpsDeviceRepository deviceRepository;
    @Mock
    private DeviceCredentialCryptoService cryptoService;
    @Mock
    private MosquittoDynamicSecurityClient brokerClient;

    private BrokerProvisioningTransactionService service;

    private final UUID credentialId = UUID.randomUUID();
    private final UUID deviceId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new BrokerProvisioningTransactionService(
                credentialRepository, deviceRepository, cryptoService, brokerClient);
    }

    private GpsDeviceCredential credential(String status, String syncStatus) {
        GpsDeviceCredential credential = new GpsDeviceCredential();
        credential.setDeviceId(deviceId);
        credential.setStatus(status);
        credential.setBrokerSyncStatus(syncStatus);
        credential.setMqttUsername("dev-user");
        credential.setMqttClientId("dev-client");
        credential.setEncryptedMqttPassword("enc-pw");
        return credential;
    }

    private GpsDevice device() {
        GpsDevice device = new GpsDevice();
        device.setDeviceCode("GPS-001");
        return device;
    }

    @Test
    void synchronizeMissingCredentialDoesNothing() {
        when(credentialRepository.findById(credentialId)).thenReturn(Optional.empty());

        service.synchronize(credentialId);

        verifyNoInteractions(deviceRepository, cryptoService, brokerClient);
        verify(credentialRepository, never()).save(any());
    }

    @Test
    void synchronizeSkipsWhenNotPendingOrFailed() {
        when(credentialRepository.findById(credentialId))
                .thenReturn(Optional.of(credential("ACTIVE", "SYNCED")));

        service.synchronize(credentialId);

        verifyNoInteractions(deviceRepository, cryptoService, brokerClient);
        verify(credentialRepository, never()).save(any());
    }

    @Test
    void synchronizeSkipsWhenBackoffNotElapsed() {
        GpsDeviceCredential credential = credential("ACTIVE", "FAILED");
        credential.setBrokerSyncNextAttemptAt(Instant.now().plus(5, ChronoUnit.MINUTES));
        when(credentialRepository.findById(credentialId)).thenReturn(Optional.of(credential));

        service.synchronize(credentialId);

        verifyNoInteractions(deviceRepository, cryptoService, brokerClient);
        verify(credentialRepository, never()).save(any());
    }

    @Test
    void synchronizeActiveProvisionsBrokerAndMarksReady() {
        GpsDeviceCredential credential = credential("ACTIVE", "PENDING");
        GpsDevice device = device();
        when(credentialRepository.findById(credentialId)).thenReturn(Optional.of(credential));
        when(deviceRepository.findById(deviceId)).thenReturn(Optional.of(device));
        when(cryptoService.decryptSecret("enc-pw")).thenReturn("plain-pw");

        service.synchronize(credentialId);

        verify(brokerClient).provision("dev-user", "plain-pw", "dev-client");
        assertThat(credential.getBrokerSyncStatus()).isEqualTo("SYNCED");
        assertThat(credential.getBrokerSyncedAt()).isNotNull();
        assertThat(credential.getBrokerSyncNextAttemptAt()).isNull();
        assertThat(device.getProvisioningStatus()).isEqualTo("READY");
        assertThat(device.getBrokerSyncError()).isNull();
        verify(credentialRepository).save(credential);
        verify(deviceRepository).save(device);
    }

    @Test
    void synchronizeActiveFallsBackToUsernameWhenClientIdMissing() {
        GpsDeviceCredential credential = credential("ACTIVE", "PENDING");
        credential.setMqttClientId(null);
        when(credentialRepository.findById(credentialId)).thenReturn(Optional.of(credential));
        when(deviceRepository.findById(deviceId)).thenReturn(Optional.of(device()));
        when(cryptoService.decryptSecret("enc-pw")).thenReturn("plain-pw");

        service.synchronize(credentialId);

        verify(brokerClient).provision("dev-user", "plain-pw", "dev-user");
    }

    @Test
    void synchronizeRevokedDisablesBroker() {
        GpsDeviceCredential credential = credential("REVOKED", "PENDING");
        GpsDevice device = device();
        when(credentialRepository.findById(credentialId)).thenReturn(Optional.of(credential));
        when(deviceRepository.findById(deviceId)).thenReturn(Optional.of(device));

        service.synchronize(credentialId);

        verify(brokerClient).disable("dev-user");
        verify(brokerClient, never()).provision(any(), any(), any());
        assertThat(credential.getBrokerSyncStatus()).isEqualTo("SYNCED");
        assertThat(device.getBrokerSyncError()).isNull();
        verify(credentialRepository).save(credential);
        verify(deviceRepository).save(device);
    }

    @Test
    void synchronizeBrokerFailureRecordsBackoffAndError() {
        GpsDeviceCredential credential = credential("ACTIVE", "PENDING");
        credential.setBrokerSyncAttempts(2);
        GpsDevice device = device();
        when(credentialRepository.findById(credentialId)).thenReturn(Optional.of(credential));
        when(deviceRepository.findById(deviceId)).thenReturn(Optional.of(device));
        when(cryptoService.decryptSecret("enc-pw")).thenReturn("plain-pw");
        doThrow(new RuntimeException("broker refused\nconnection"))
                .when(brokerClient).provision(any(), any(), any());

        service.synchronize(credentialId);

        assertThat(credential.getBrokerSyncStatus()).isEqualTo("FAILED");
        assertThat(credential.getBrokerSyncAttempts()).isEqualTo(3);
        assertThat(credential.getBrokerSyncNextAttemptAt()).isAfter(Instant.now());
        assertThat(device.getProvisioningStatus()).isEqualTo("BROKER_SYNC_FAILED");
        // newlines/tabs stripped from the persisted broker error
        assertThat(device.getBrokerSyncError()).isEqualTo("broker refused connection");
        verify(credentialRepository).save(credential);
        verify(deviceRepository).save(device);
    }
}
