package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.dto.TelemetryDto.TelemetryIngestRequest;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.GpsDeviceCredential;
import com.ventourkids.features.tracking.entity.TelemetryEvent;
import com.ventourkids.features.tracking.repository.GpsDeviceCredentialRepository;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import com.ventourkids.features.tracking.repository.TelemetryEventRepository;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TelemetryIngestServiceTest {

    @Mock private GpsDeviceRepository gpsDeviceRepository;
    @Mock private GpsDeviceCredentialRepository gpsDeviceCredentialRepository;
    @Mock private TelemetryEventRepository telemetryEventRepository;
    @Mock private TrackerAssignmentRepository trackerAssignmentRepository;
    @Mock private TelemetrySyncProcessor telemetrySyncProcessor;
    @Mock private TelemetrySignatureVerifier signatureVerifier;
    @Mock private DeviceCredentialCryptoService credentialCryptoService;

    @InjectMocks
    private TelemetryIngestService telemetryIngestService;

    private GpsDevice sampleDevice;
    private GpsDeviceCredential credential;
    private String secret = "device-secret";

    @BeforeEach
    void setUp() {
        sampleDevice = GpsDevice.builder()
                .id(UUID.randomUUID())
                .deviceCode("DEV-1001")
                .trackerState("UNASSIGNED")
                .provisioningStatus("READY")
                .build();
        credential = GpsDeviceCredential.builder()
                .id(UUID.randomUUID())
                .deviceId(sampleDevice.getId())
                .credentialRef("cred-1")
                .encryptedSecret("enc")
                .secretHash("hash")
                .status("ACTIVE")
                .build();
    }

    @Test
    void ingestTelemetry_rejectsMissingSignature() {
        TelemetryIngestRequest request = TelemetryIngestRequest.builder()
                .deviceCode("DEV-1001")
                .nonce("n1")
                .latitude(new BigDecimal("10.7"))
                .longitude(new BigDecimal("106.6"))
                .build();
        assertThrows(AppException.class, () -> telemetryIngestService.ingestTelemetry(request));
    }

    @Test
    void ingestTelemetry_SuccessWithValidHmac() {
        when(gpsDeviceRepository.findByDeviceCode("DEV-1001")).thenReturn(Optional.of(sampleDevice));
        when(gpsDeviceCredentialRepository.findByDeviceIdAndStatus(sampleDevice.getId(), "ACTIVE"))
                .thenReturn(List.of(credential));
        when(credentialCryptoService.decryptSecret("enc")).thenReturn(secret);
        when(signatureVerifier.resolvedProtocolVersion(any())).thenReturn(1);
        when(signatureVerifier.verify(any(), eq(secret))).thenReturn(true);
        when(signatureVerifier.nonceHash(anyString())).thenReturn("nonce-hash");
        when(signatureVerifier.signatureHash(anyString())).thenReturn("sig-hash");
        when(telemetryEventRepository.findByNonceHash("nonce-hash")).thenReturn(Optional.empty());
        when(trackerAssignmentRepository.findByDeviceIdAndActiveTrue(sampleDevice.getId())).thenReturn(Optional.empty());
        when(telemetryEventRepository.save(any(TelemetryEvent.class))).thenAnswer(i -> {
            TelemetryEvent event = i.getArgument(0);
            event.setId(UUID.randomUUID());
            return event;
        });

        TelemetryIngestRequest request = TelemetryIngestRequest.builder()
                .deviceCode("DEV-1001")
                .nonce("n1")
                .signature("sig")
                .latitude(new BigDecimal("10.762622"))
                .longitude(new BigDecimal("106.660172"))
                .speedKph(new BigDecimal("35.5"))
                .batteryLevel(85)
                .recordedAt(Instant.now())
                .build();

        var response = telemetryIngestService.ingestTelemetry(request);

        assertNotNull(response.getEventId());
        assertEquals("ACCEPTED", response.getStatus());
        verify(telemetrySyncProcessor).processTelemetry(any(), any());
        verify(gpsDeviceRepository).save(sampleDevice);
    }
}
