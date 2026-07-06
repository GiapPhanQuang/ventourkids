package com.ventourkids.features.tracking.testutil;

import com.ventourkids.features.tracking.dto.RestTelemetryRequest;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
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
}
