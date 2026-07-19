package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.dto.RestTelemetryRequest;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class TelemetrySignatureVerifierV2Test {
    private static final String SECRET = "hmac-secret-for-golden-vector";
    private static final String EXPECTED_CANONICAL = "v2|R1BTLTAwMDE|Y3JlZC0yMDI2LTAx|"
            + "11111111-2222-3333-4444-555555555555|aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee|42|"
            + "QUFFQ0F3UUZCZ2NJQ1FvTERBME9Edw|POSITION|10.77653|106.700981|5.5|GPS|"
            + "37.25|180|12.34|87|72|dmstZncvMi4x|1|1784435400123";
    private static final String EXPECTED_SIGNATURE = "Pl3TJyGGm1me6pAC5KtqwG6DZacP1Om3-cZ8DVDnTHc";
    private final TelemetrySignatureVerifier verifier = new TelemetrySignatureVerifier();

    @Test
    void protocolV2MatchesGoldenVector() {
        RestTelemetryRequest unsigned = request("");

        assertThat(verifier.canonicalPayload(unsigned)).isEqualTo(EXPECTED_CANONICAL);
        assertThat(verifier.sign(unsigned, SECRET)).isEqualTo(EXPECTED_SIGNATURE);
        assertThat(verifier.verify(request(EXPECTED_SIGNATURE), SECRET)).isTrue();
    }

    @Test
    void coordinateTamperingInvalidatesSignature() {
        RestTelemetryRequest original = request(EXPECTED_SIGNATURE);
        RestTelemetryRequest tampered = new RestTelemetryRequest(
                original.protocolVersion(), original.deviceCode(), original.credentialRef(), original.bootId(),
                original.eventId(), original.sequenceNo(), original.nonce(), original.signature(),
                original.eventType(), new BigDecimal("10.77654"), original.longitude(),
                original.accuracyMeters(), original.sourceType(), original.speedKph(),
                original.headingDegrees(), original.altitudeMeters(), original.batteryLevel(),
                original.signalQuality(), original.firmwareVersion(), original.buffered(), original.recordedAt());

        assertThat(verifier.verify(tampered, SECRET)).isFalse();
    }

    private RestTelemetryRequest request(String signature) {
        return new RestTelemetryRequest(
                2,
                "GPS-0001",
                "cred-2026-01",
                UUID.fromString("11111111-2222-3333-4444-555555555555"),
                UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee"),
                42L,
                "AAECAwQFBgcICQoLDA0ODw",
                signature,
                "POSITION",
                new BigDecimal("10.776530"),
                new BigDecimal("106.7009810"),
                new BigDecimal("5.50"),
                "gps",
                new BigDecimal("37.250"),
                new BigDecimal("180.00"),
                new BigDecimal("12.340"),
                87,
                72,
                "vk-fw/2.1",
                true,
                Instant.parse("2026-07-19T04:30:00.123Z"));
    }
}
