package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.dto.TelemetryDto.TelemetryIngestRequest;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.Locale;

@Component
public class TelemetrySignatureVerifier {
    private static final String HMAC_ALGORITHM = "HmacSHA256";

    public boolean verify(TelemetryIngestRequest request, String credentialSecret) {
        if (request == null || request.getSignature() == null || credentialSecret == null) {
            return false;
        }
        try {
            byte[] expected = hmac(credentialSecret, canonicalPayload(request));
            byte[] supplied = resolvedProtocolVersion(request) >= 2
                    ? Base64.getUrlDecoder().decode(request.getSignature())
                    : Base64.getDecoder().decode(request.getSignature());
            return MessageDigest.isEqual(expected, supplied);
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    public String sign(TelemetryIngestRequest request, String credentialSecret) {
        byte[] signature = hmac(credentialSecret, canonicalPayload(request));
        return resolvedProtocolVersion(request) >= 2
                ? Base64.getUrlEncoder().withoutPadding().encodeToString(signature)
                : Base64.getEncoder().encodeToString(signature);
    }

    public String signatureHash(String signature) {
        return sha256Base64(signature);
    }

    public String nonceHash(String nonce) {
        return sha256Base64(nonce);
    }

    public int resolvedProtocolVersion(TelemetryIngestRequest request) {
        if (request.getProtocolVersion() != null) {
            return request.getProtocolVersion();
        }
        if (request.getBootId() != null || (request.getCredentialRef() != null && !request.getCredentialRef().isBlank())) {
            return 2;
        }
        return 1;
    }

    public String canonicalPayload(TelemetryIngestRequest request) {
        if (resolvedProtocolVersion(request) >= 2) {
            return canonicalV2(request);
        }
        return String.join("|",
                safe(request.getDeviceCode()),
                request.getEventId() == null ? "" : request.getEventId().toString(),
                request.getSequenceNo() == null ? "" : request.getSequenceNo().toString(),
                safe(request.getNonce()),
                canonicalDecimal(request.getLatitude()),
                canonicalDecimal(request.getLongitude()),
                request.getRecordedAt() == null ? "" : request.getRecordedAt().toString(),
                canonicalDecimal(request.getAccuracyMeters()),
                safe(request.getSourceType()),
                request.getBatteryLevel() == null ? "" : request.getBatteryLevel().toString(),
                request.getSignalQuality() == null ? "" : request.getSignalQuality().toString());
    }

    private String canonicalV2(TelemetryIngestRequest request) {
        String eventType = request.getEventType() == null ? "POSITION" : request.getEventType();
        return String.join("|",
                "v2",
                encoded(request.getDeviceCode()),
                encoded(request.getCredentialRef()),
                request.getBootId() == null ? "" : request.getBootId().toString(),
                request.getEventId() == null ? "" : request.getEventId().toString(),
                request.getSequenceNo() == null ? "" : request.getSequenceNo().toString(),
                encoded(request.getNonce()),
                eventType.toUpperCase(Locale.ROOT),
                canonicalDecimal(request.getLatitude()),
                canonicalDecimal(request.getLongitude()),
                canonicalDecimal(request.getAccuracyMeters()),
                safe(request.getSourceType()).toUpperCase(Locale.ROOT),
                canonicalDecimal(request.getSpeedKph()),
                canonicalDecimal(request.getHeadingDegrees()),
                canonicalDecimal(request.getAltitudeMeters()),
                request.getBatteryLevel() == null ? "" : request.getBatteryLevel().toString(),
                request.getSignalQuality() == null ? "" : request.getSignalQuality().toString(),
                encoded(request.getFirmwareVersion()),
                Boolean.TRUE.equals(request.getBuffered()) ? "1" : "0",
                request.getRecordedAt() == null ? "" : Long.toString(request.getRecordedAt().toEpochMilli()));
    }

    private byte[] hmac(String credential, String canonicalPayload) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(credential.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            return mac.doFinal(canonicalPayload.getBytes(StandardCharsets.UTF_8));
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

    private String encoded(String value) {
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(safe(value).getBytes(StandardCharsets.UTF_8));
    }
}
