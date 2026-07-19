package com.ventourkids.features.tracking.testutil;

import com.ventourkids.features.tracking.dto.RestTelemetryRequest;
import com.ventourkids.features.tracking.entity.AssignmentTargetType;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.IngestionSource;
import com.ventourkids.features.tracking.entity.SourceType;
import com.ventourkids.features.tracking.entity.TelemetryEvent;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.entity.TrackerState;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

public final class TelemetryTestFactory {
    public static final String DEFAULT_DEVICE_CODE = "VTK-GPS-TEST-001";
    public static final UUID DEFAULT_EVENT_ID = UUID.fromString("b7f0d9d0-4f8f-4a10-8b8b-7de3c74c9d21");
    public static final long DEFAULT_SEQUENCE_NO = 1024L;
    public static final String DEFAULT_NONCE = "random-nonce";
    public static final String DEFAULT_CREDENTIAL = "test-hmac-credential";
    public static final BigDecimal DEFAULT_LAT = new BigDecimal("21.028511");
    public static final BigDecimal DEFAULT_LNG = new BigDecimal("105.804817");
    public static final Instant DEFAULT_RECORDED_AT = Instant.now();

    private TelemetryTestFactory() {
    }

    public static RestTelemetryRequest validRequest() {
        RestTelemetryRequest unsigned = new RestTelemetryRequest(
                DEFAULT_DEVICE_CODE,
                DEFAULT_EVENT_ID,
                DEFAULT_SEQUENCE_NO,
                DEFAULT_NONCE,
                "unsigned",
                DEFAULT_LAT,
                DEFAULT_LNG,
                new BigDecimal("5.0"),
                "GPS",
                85,
                90,
                DEFAULT_RECORDED_AT);
        return withSignature(unsigned, signatureFor(unsigned, DEFAULT_CREDENTIAL));
    }

    public static RestTelemetryRequest withSignature(RestTelemetryRequest request, String signature) {
        return new RestTelemetryRequest(
                request.deviceCode(),
                request.eventId(),
                request.sequenceNo(),
                request.nonce(),
                signature,
                request.latitude(),
                request.longitude(),
                request.accuracyMeters(),
                request.sourceType(),
                request.batteryLevel(),
                request.signalQuality(),
                request.recordedAt());
    }

    public static RestTelemetryRequest validRequestWithCoordinates(BigDecimal lat, BigDecimal lng) {
        return new RestTelemetryRequest(
                DEFAULT_DEVICE_CODE,
                DEFAULT_EVENT_ID,
                DEFAULT_SEQUENCE_NO,
                DEFAULT_NONCE,
                "unsigned",
                lat,
                lng,
                new BigDecimal("5.0"),
                "GPS",
                85,
                90,
                DEFAULT_RECORDED_AT);
    }

    public static RestTelemetryRequest validRequestWithRecordedAt(Instant recordedAt) {
        return new RestTelemetryRequest(
                DEFAULT_DEVICE_CODE,
                DEFAULT_EVENT_ID,
                DEFAULT_SEQUENCE_NO,
                DEFAULT_NONCE,
                "unsigned",
                DEFAULT_LAT,
                DEFAULT_LNG,
                new BigDecimal("5.0"),
                "GPS",
                85,
                90,
                recordedAt);
    }

    public static RestTelemetryRequest validRequestWithBattery(int battery) {
        return new RestTelemetryRequest(
                DEFAULT_DEVICE_CODE,
                DEFAULT_EVENT_ID,
                DEFAULT_SEQUENCE_NO,
                DEFAULT_NONCE,
                "unsigned",
                DEFAULT_LAT,
                DEFAULT_LNG,
                new BigDecimal("5.0"),
                "GPS",
                battery,
                90,
                DEFAULT_RECORDED_AT);
    }

    public static TelemetryEvent telemetry(UUID assignmentId, BigDecimal lat, BigDecimal lng, Instant recordedAt) {
        TelemetryEvent event = new TelemetryEvent();
        event.setId(UUID.randomUUID());
        GpsDevice device = new GpsDevice();
        device.setId(UUID.randomUUID());
        device.setDeviceCode(DEFAULT_DEVICE_CODE);
        device.setTrackerState(TrackerState.ACTIVE);
        event.setDevice(device);
        event.setAssignmentId(assignmentId);
        event.setEventId(UUID.randomUUID());
        event.setSequenceNo(1L);
        event.setNonceHash("hash");
        event.setSignatureHash("sig");
        event.setLatitude(lat);
        event.setLongitude(lng);
        event.setAccuracyMeters(new BigDecimal("5.0"));
        event.setSourceType(SourceType.GPS);
        event.setBatteryLevel(85);
        event.setSignalQuality(90);
        event.setRecordedAt(recordedAt);
        event.setReceivedAt(recordedAt);
        event.setIngestionSource(IngestionSource.REST);
        return event;
    }

    public static List<TelemetryEvent> telemetryTrail(UUID assignmentId, Instant start, int count) {
        List<TelemetryEvent> list = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            list.add(telemetry(assignmentId, DEFAULT_LAT.add(new BigDecimal(i * 0.001)), DEFAULT_LNG.add(new BigDecimal(i * 0.001)), start.plusSeconds(i * 10L)));
        }
        return list;
    }

    public static TrackerAssignment vehicleAssignment(UUID operationPlanId) {
        TrackerAssignment assignment = new TrackerAssignment();
        assignment.setId(UUID.randomUUID());
        GpsDevice device = new GpsDevice();
        device.setId(UUID.randomUUID());
        device.setDeviceCode(DEFAULT_DEVICE_CODE);
        device.setTrackerState(TrackerState.ACTIVE);
        assignment.setDevice(device);
        assignment.setTargetType(AssignmentTargetType.VEHICLE);
        assignment.setTargetId(UUID.randomUUID());
        assignment.setOperationPlanId(operationPlanId);
        assignment.setActive(true);
        return assignment;
    }

    public static TrackerAssignment selectedStudentAssignment(UUID operationPlanId, UUID studentId, boolean authorized, String reason) {
        TrackerAssignment assignment = new TrackerAssignment();
        assignment.setId(UUID.randomUUID());
        GpsDevice device = new GpsDevice();
        device.setId(UUID.randomUUID());
        device.setDeviceCode(DEFAULT_DEVICE_CODE);
        device.setTrackerState(TrackerState.ACTIVE);
        assignment.setDevice(device);
        assignment.setTargetType(AssignmentTargetType.SELECTED_STUDENT);
        assignment.setTargetId(studentId);
        assignment.setOperationPlanId(operationPlanId);
        assignment.setSchoolConfirmedAuthorization(authorized);
        assignment.setSelectedTrackerReason(reason);
        assignment.setActive(true);
        return assignment;
    }

    public static Authentication authWithRole(String role) {
        String authority = role.startsWith("ROLE_") ? role : "ROLE_" + role;
        return new UsernamePasswordAuthenticationToken(UUID.randomUUID().toString(), null,
                Collections.singletonList(new SimpleGrantedAuthority(authority)));
    }

    public static Authentication parentAuth(UUID accountId) {
        return new UsernamePasswordAuthenticationToken(accountId != null ? accountId.toString() : UUID.randomUUID().toString(), null,
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_PARENT")));
    }

    public static Authentication managerAuth(UUID accountId) {
        return new UsernamePasswordAuthenticationToken(accountId != null ? accountId.toString() : UUID.randomUUID().toString(), null,
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_TOUR_MANAGER")));
    }

    public static String signatureFor(RestTelemetryRequest request, String credential) {
        String canonical = String.join("|",
                request.deviceCode(),
                request.eventId().toString(),
                request.sequenceNo().toString(),
                request.nonce(),
                request.latitude().stripTrailingZeros().toPlainString(),
                request.longitude().stripTrailingZeros().toPlainString(),
                request.recordedAt().toString(),
                request.accuracyMeters().stripTrailingZeros().toPlainString(),
                request.sourceType(),
                request.batteryLevel().toString(),
                request.signalQuality().toString());
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(credential.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return Base64.getEncoder().encodeToString(mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    /**
     * Returns a copy of {@code request} with the {@code buffered} flag set to the given value.
     * Uses the full canonical RestTelemetryRequest constructor.
     */
    public static RestTelemetryRequest withBuffered(RestTelemetryRequest request, boolean buffered) {
        return new RestTelemetryRequest(
                request.protocolVersion(),
                request.deviceCode(),
                request.credentialRef(),
                request.bootId(),
                request.eventId(),
                request.sequenceNo(),
                request.nonce(),
                request.signature(),
                request.eventType(),
                request.latitude(),
                request.longitude(),
                request.accuracyMeters(),
                request.sourceType(),
                request.speedKph(),
                request.headingDegrees(),
                request.altitudeMeters(),
                request.batteryLevel(),
                request.signalQuality(),
                request.firmwareVersion(),
                buffered,
                request.recordedAt());
    }
}

