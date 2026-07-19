package com.ventourkids.features.tracking.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.ventourkids.common.exception.AppException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.EnumMap;
import java.util.Map;

@Service
public class DeviceQrCodeService {
    private static final int QR_SIZE_PX = 256;
    private static final String V1_PREFIX = "ventourkids:gps-device:v1:";
    private static final String V2_PREFIX = "ventourkids:gps-device:v2:";
    private static final String DATA_URI_PREFIX = "data:image/png;base64,";
    private final byte[] signingKey;
    private final SecureRandom secureRandom = new SecureRandom();

    @Autowired
    public DeviceQrCodeService(@Value("${app.encryption-key:}") String configuredKey) {
        this.signingKey = deriveKey(configuredKey);
    }

    public DeviceQrCodeService() {
        this.signingKey = deriveKey("ventourkids-local-qr-signing-key");
    }

    public String payloadFor(String deviceCode) {
        byte[] nonceBytes = new byte[16];
        secureRandom.nextBytes(nonceBytes);
        String encodedDeviceCode = encode(deviceCode);
        String nonce = Base64.getUrlEncoder().withoutPadding().encodeToString(nonceBytes);
        String signed = encodedDeviceCode + ":" + nonce;
        return V2_PREFIX + signed + ":" + sign(signed);
    }

    public String deviceCodeFrom(String payloadOrDeviceCode) {
        if (payloadOrDeviceCode == null || payloadOrDeviceCode.isBlank()) {
            throw invalidQr();
        }
        String normalized = payloadOrDeviceCode.trim();
        if (normalized.startsWith(V2_PREFIX)) {
            return verifiedDeviceCodeFrom(normalized);
        }
        if (normalized.startsWith(V1_PREFIX)) {
            return normalized.substring(V1_PREFIX.length());
        }
        return normalized;
    }

    public String verifiedDeviceCodeFrom(String signedQrPayload) {
        if (signedQrPayload == null || signedQrPayload.isBlank()) {
            throw invalidQr();
        }
        String normalized = signedQrPayload.trim();
        if (!normalized.startsWith(V2_PREFIX)) {
            throw invalidQr();
        }
        String[] parts = normalized.substring(V2_PREFIX.length()).split(":", -1);
        if (parts.length != 3
                || !isCanonicalNonce(parts[1])
                || !constantTimeEquals(sign(parts[0] + ":" + parts[1]), parts[2])) {
            throw invalidQr();
        }
        try {
            String deviceCode = new String(Base64.getUrlDecoder().decode(parts[0]), StandardCharsets.UTF_8);
            if (deviceCode.isBlank() || deviceCode.contains("/")) {
                throw invalidQr();
            }
            return deviceCode;
        } catch (IllegalArgumentException exception) {
            throw invalidQr();
        }
    }

    public String pngDataUriFor(String payload) {
        try {
            Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
            hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
            hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
            hints.put(EncodeHintType.MARGIN, 2);
            BitMatrix bitMatrix = new QRCodeWriter().encode(
                    payload, BarcodeFormat.QR_CODE, QR_SIZE_PX, QR_SIZE_PX, hints);
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(bitMatrix, "PNG", output);
            return DATA_URI_PREFIX + Base64.getEncoder().encodeToString(output.toByteArray());
        } catch (WriterException | IOException exception) {
            throw new IllegalStateException("Could not generate GPS device QR code", exception);
        }
    }

    private String sign(String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(signingKey, "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException("Could not sign GPS device QR code", exception);
        }
    }

    private boolean constantTimeEquals(String expected, String actual) {
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                actual.getBytes(StandardCharsets.UTF_8));
    }

    private String encode(String value) {
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private boolean isCanonicalNonce(String nonce) {
        try {
            byte[] decoded = Base64.getUrlDecoder().decode(nonce);
            return decoded.length == 16
                    && Base64.getUrlEncoder().withoutPadding().encodeToString(decoded).equals(nonce);
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private byte[] deriveKey(String configuredKey) {
        try {
            if (configuredKey != null && !configuredKey.isBlank()) {
                try {
                    byte[] decoded = Base64.getDecoder().decode(configuredKey);
                    if (decoded.length >= 32) {
                        return decoded;
                    }
                } catch (IllegalArgumentException ignored) {
                    // Hash non-base64 development values below.
                }
            }
            return MessageDigest.getInstance("SHA-256")
                    .digest(String.valueOf(configuredKey).getBytes(StandardCharsets.UTF_8));
        } catch (Exception exception) {
            throw new IllegalStateException("Could not initialize QR signing key", exception);
        }
    }

    private AppException invalidQr() {
        return new AppException(
                TrackingErrorCodes.QR_DEVICE_CODE_INVALID,
                "GPS device QR code is invalid",
                HttpStatus.BAD_REQUEST);
    }
}
