package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.dto.RestTelemetryRequest;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;

@Component
public class TelemetrySignatureVerifier {
    private static final String HMAC_ALGORITHM = "HmacSHA256";

    public boolean verify(RestTelemetryRequest request, String credential) {
        String expected = hmacBase64(credential, canonicalPayload(request));
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                request.signature().getBytes(StandardCharsets.UTF_8));
    }

    public String signatureHash(String signature) {
        return sha256Base64(signature);
    }

    public String nonceHash(String nonce) {
        return sha256Base64(nonce);
    }

    public String canonicalPayload(RestTelemetryRequest request) {
        return String.join("|",
                safe(request.deviceCode()),
                request.eventId() == null ? "" : request.eventId().toString(),
                request.sequenceNo() == null ? "" : request.sequenceNo().toString(),
                safe(request.nonce()),
                canonicalDecimal(request.latitude()),
                canonicalDecimal(request.longitude()),
                request.recordedAt() == null ? "" : request.recordedAt().toString(),
                canonicalDecimal(request.accuracyMeters()),
                safe(request.sourceType()),
                request.batteryLevel() == null ? "" : request.batteryLevel().toString(),
                request.signalQuality() == null ? "" : request.signalQuality().toString());
    }

    private String hmacBase64(String credential, String canonicalPayload) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(credential.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            return Base64.getEncoder().encodeToString(mac.doFinal(canonicalPayload.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to verify telemetry signature", exception);
        }
    }

    private String sha256Base64(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return Base64.getEncoder().encodeToString(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private String safe(String value) {
        return value == null ? "" : value.trim();
    }

    private String canonicalDecimal(BigDecimal value) {
        return value == null ? "" : value.stripTrailingZeros().toPlainString();
    }
}
