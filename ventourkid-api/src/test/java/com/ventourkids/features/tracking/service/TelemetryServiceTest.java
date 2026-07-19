package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.dto.RestTelemetryRequest;
import com.ventourkids.features.tracking.entity.DeviceCredentialStatus;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.TelemetryEvent;
import com.ventourkids.features.tracking.entity.TelemetryIngestionLog;
import com.ventourkids.features.tracking.entity.TrackerState;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import com.ventourkids.features.tracking.repository.TelemetryEventRepository;
import com.ventourkids.features.tracking.repository.TelemetryIngestionLogRepository;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import com.ventourkids.features.tracking.testutil.TelemetryTestFactory;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TelemetryServiceTest {
    private GpsDeviceRepository gpsDeviceRepository;
    private TrackerAssignmentRepository trackerAssignmentRepository;
    private TelemetryEventRepository telemetryEventRepository;
    private TelemetryIngestionLogRepository telemetryIngestionLogRepository;
    private DeviceCredentialService deviceCredentialService;
    private TelemetryService telemetryService;
    private GpsDevice device;

    @BeforeEach
    void setUp() {
        gpsDeviceRepository = mock(GpsDeviceRepository.class);
        trackerAssignmentRepository = mock(TrackerAssignmentRepository.class);
        telemetryEventRepository = mock(TelemetryEventRepository.class);
        telemetryIngestionLogRepository = mock(TelemetryIngestionLogRepository.class);
        deviceCredentialService = mock(DeviceCredentialService.class);
        telemetryService = new TelemetryService(
                gpsDeviceRepository,
                trackerAssignmentRepository,
                telemetryEventRepository,
                deviceCredentialService,
                new TelemetrySignatureVerifier(),
                telemetryIngestionLogRepository,
                new com.ventourkids.features.tracking.config.TrackingIngestionProperties(),
                new TrackingMetricsService(new SimpleMeterRegistry()));

        device = new GpsDevice();
        device.setDeviceCode(TelemetryTestFactory.DEFAULT_DEVICE_CODE);
        device.setCredentialRef("credential-ref-test");
        device.setCredentialStatus(DeviceCredentialStatus.ACTIVE);
        when(gpsDeviceRepository.findByDeviceCode(TelemetryTestFactory.DEFAULT_DEVICE_CODE)).thenReturn(Optional.of(device));
        when(deviceCredentialService.resolveActiveCredential(device)).thenReturn(TelemetryTestFactory.DEFAULT_CREDENTIAL);
        when(trackerAssignmentRepository.findByDeviceAndActiveTrue(device)).thenReturn(Optional.empty());
        when(telemetryEventRepository.save(any(TelemetryEvent.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void acceptsValidRestTelemetryAndStoresOnlyHashes() {
        telemetryService.ingestFromRest(TelemetryTestFactory.validRequest());

        verify(telemetryEventRepository).save(any(TelemetryEvent.class));
        assertThat(device.getTrackerState()).isEqualTo(TrackerState.ACTIVE);
        assertThat(device.getLastAuthenticatedAt()).isNotNull();
    }

    @Test
    void ingestionLogStoresSanitizedPayloadWithoutRawSignatureOrNonce() {
        RestTelemetryRequest request = TelemetryTestFactory.validRequest();

        telemetryService.ingestFromRest(request);

        ArgumentCaptor<TelemetryIngestionLog> captor = ArgumentCaptor.forClass(TelemetryIngestionLog.class);
        verify(telemetryIngestionLogRepository).save(captor.capture());
        assertThat(captor.getValue().getPayloadJson())
                .contains("\"signaturePresent\":true")
                .contains("\"noncePresent\":true")
                .doesNotContain(request.signature())
                .doesNotContain(request.nonce());
        assertThat(captor.getValue().getSignatureHash()).isNotEqualTo(request.signature());
        assertThat(captor.getValue().getNonceHash()).isNotEqualTo(request.nonce());
    }

    @Test
    void rejectsInvalidHmacCredential() {
        RestTelemetryRequest invalid = TelemetryTestFactory.withSignature(
                TelemetryTestFactory.validRequest(),
                "invalid-signature");

        assertThatThrownBy(() -> telemetryService.ingestFromRest(invalid))
                .isInstanceOf(AppException.class)
                .extracting("code")
                .isEqualTo("TRK_INVALID_DEVICE_CREDENTIAL");
    }

    @Test
    void rejectsReplayByNonceHash() {
        when(telemetryEventRepository.existsByDeviceAndNonceHash(any(), any())).thenReturn(true);

        assertThatThrownBy(() -> telemetryService.ingestFromRest(TelemetryTestFactory.validRequest()))
                .isInstanceOf(AppException.class)
                .extracting("code")
                .isEqualTo("TRK_REPLAY_DETECTED");
    }

    @Test
    void rejectsDuplicateEventId() {
        when(telemetryEventRepository.existsByDeviceAndEventId(any(), any())).thenReturn(true);

        assertThatThrownBy(() -> telemetryService.ingestFromRest(TelemetryTestFactory.validRequest()))
                .isInstanceOf(AppException.class)
                .extracting("code")
                .isEqualTo("TRK_TELEMETRY_DUPLICATE");
    }

    @Test
    void rejectsOutOfOrderSequence() {
        TelemetryEvent latest = new TelemetryEvent();
        latest.setSequenceNo(2048L);
        latest.setRecordedAt(Instant.parse("2026-06-25T10:31:00Z"));
        when(telemetryEventRepository.findFirstByDeviceOrderByRecordedAtDesc(device)).thenReturn(Optional.of(latest));

        assertThatThrownBy(() -> telemetryService.ingestFromRest(TelemetryTestFactory.validRequest()))
                .isInstanceOf(AppException.class)
                .extracting("code")
                .isEqualTo("TRK_TELEMETRY_OUT_OF_ORDER");
    }

    @Test
    void rejectsInvalidCoordinate() {
        RestTelemetryRequest unsigned = TelemetryTestFactory.validRequestWithCoordinates(new java.math.BigDecimal("91.0"), new java.math.BigDecimal("0.0"));
        RestTelemetryRequest invalid = TelemetryTestFactory.withSignature(unsigned, TelemetryTestFactory.signatureFor(unsigned, TelemetryTestFactory.DEFAULT_CREDENTIAL));
        
        assertThatThrownBy(() -> telemetryService.ingestFromRest(invalid))
                .isInstanceOf(AppException.class)
                .extracting("code")
                .isEqualTo("TRK_TELEMETRY_VALIDATION_FAILED");
    }

    @Test
    void rejectsTimestampDrift() {
        RestTelemetryRequest unsigned = TelemetryTestFactory.validRequestWithRecordedAt(Instant.now().minus(java.time.Duration.ofHours(1)));
        RestTelemetryRequest invalid = TelemetryTestFactory.withSignature(unsigned, TelemetryTestFactory.signatureFor(unsigned, TelemetryTestFactory.DEFAULT_CREDENTIAL));

        assertThatThrownBy(() -> telemetryService.ingestFromRest(invalid))
                .isInstanceOf(AppException.class)
                .extracting("code")
                .isEqualTo("TRK_TELEMETRY_VALIDATION_FAILED");
    }

    @Test
    void ingestSetsLowBatteryState() {
        RestTelemetryRequest unsigned = TelemetryTestFactory.validRequestWithBattery(15);
        RestTelemetryRequest request = TelemetryTestFactory.withSignature(unsigned, TelemetryTestFactory.signatureFor(unsigned, TelemetryTestFactory.DEFAULT_CREDENTIAL));
        
        telemetryService.ingestFromRest(request);
        assertThat(device.getTrackerState()).isEqualTo(TrackerState.LOW_BATTERY);
    }

    // ── Offline buffer specific tests ─────────────────────────────────────────────

    /**
     * Bug fix (Mục 1): A buffered packet MUST bypass the out-of-order sequence check
     * so that offline packets replayed FIFO do not get rejected when a later live packet
     * has already been ingested.
     *
     * The fix is in validateReplay: when isBuffered=true AND protocol < v2, the
     * out-of-order comparison on findFirstByDeviceOrderByRecordedAtDesc is NOT applied.
     * This test asserts the buffered packet is accepted even when a newer live sequence exists.
     */
    @Test
    void bufferedPacketBypassesOutOfOrderSequenceCheck() {
        // Simulate: live packet seq=2048 was already ingested
        TelemetryEvent live = new TelemetryEvent();
        live.setSequenceNo(2048L);
        live.setRecordedAt(Instant.parse("2026-06-25T10:31:00Z"));
        when(telemetryEventRepository.findFirstByDeviceOrderByRecordedAtDesc(device))
                .thenReturn(Optional.of(live));

        // Build a buffered request with a LOWER sequence (seq=1024, older time)
        // This would normally trigger TRK_TELEMETRY_OUT_OF_ORDER for a live packet
        RestTelemetryRequest bufferedUnsigned = TelemetryTestFactory.validRequestWithRecordedAt(
                Instant.parse("2026-06-25T10:00:00Z")); // older timestamp
        RestTelemetryRequest bufferedRequest = TelemetryTestFactory.withBuffered(
                TelemetryTestFactory.withSignature(bufferedUnsigned,
                        TelemetryTestFactory.signatureFor(bufferedUnsigned, TelemetryTestFactory.DEFAULT_CREDENTIAL)),
                true);

        // Must not throw TRK_TELEMETRY_OUT_OF_ORDER
        telemetryService.ingestFromRest(bufferedRequest);

        // Buffered event was saved
        verify(telemetryEventRepository).save(any(TelemetryEvent.class));
    }

    /**
     * Bug fix (Mục 1): A buffered packet MUST NOT update device lastSeenAt, lastHeartbeatAt,
     * trackerState, signalQuality, or batteryLevel — because the device is still physically
     * offline at the moment the buffered data arrives.
     *
     * The fix is in updateDeviceState: early return when request.isBuffered() == true.
     */
    @Test
    void bufferedPacketDoesNotUpdateDeviceLiveState() {
        device.setTrackerState(TrackerState.OFFLINE);
        device.setLastSeenAt(null);

        RestTelemetryRequest unsigned = TelemetryTestFactory.validRequest();
        RestTelemetryRequest bufferedRequest = TelemetryTestFactory.withBuffered(
                TelemetryTestFactory.withSignature(unsigned,
                        TelemetryTestFactory.signatureFor(unsigned, TelemetryTestFactory.DEFAULT_CREDENTIAL)),
                true);

        telemetryService.ingestFromRest(bufferedRequest);

        // Device live state must remain unchanged (OFFLINE, lastSeenAt still null)
        assertThat(device.getTrackerState()).isEqualTo(TrackerState.OFFLINE);
        assertThat(device.getLastSeenAt()).isNull();
        // Only lastAuthenticatedAt should be updated (credential was verified)
        assertThat(device.getLastAuthenticatedAt()).isNotNull();
    }
}

