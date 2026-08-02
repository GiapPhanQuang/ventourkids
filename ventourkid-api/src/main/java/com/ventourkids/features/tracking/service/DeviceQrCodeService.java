package com.ventourkids.features.tracking.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class DeviceQrCodeService {

    private static final int QR_SIZE_PX = 320;

    private final GpsDeviceRepository gpsDeviceRepository;
    private final DeviceCredentialCryptoService cryptoService;

    public String generateQrToken(UUID deviceId) {
        GpsDevice device = gpsDeviceRepository.findById(deviceId)
                .orElseThrow(() -> new IllegalArgumentException("Device not found: " + deviceId));
        String raw = device.getDeviceCode() + ":" + System.currentTimeMillis();
        return cryptoService.encryptSecret(raw);
    }

    /** PNG QR chỉ mã hoá {@code payload} (deviceCode:credentialRef) — không bao giờ nhúng secret vào QR. */
    public String generateQrDataUri(String payload) {
        try {
            QRCodeWriter writer = new QRCodeWriter();
            BitMatrix matrix = writer.encode(payload, BarcodeFormat.QR_CODE, QR_SIZE_PX, QR_SIZE_PX,
                    Map.of(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M, EncodeHintType.MARGIN, 1));
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(matrix, "PNG", out);
            String base64 = Base64.getEncoder().encodeToString(out.toByteArray());
            return "data:image/png;base64," + base64;
        } catch (WriterException | IOException exception) {
            throw new RuntimeException("Error generating QR code", exception);
        }
    }

    public Optional<GpsDevice> parseAndValidateQrToken(String token) {
        try {
            String decrypted = cryptoService.decryptSecret(token);
            String[] parts = decrypted.split(":");
            if (parts.length < 1) return Optional.empty();
            String deviceCode = parts[0];
            return gpsDeviceRepository.findByDeviceCode(deviceCode);
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    /**
     * Resolve a scanned payload to a device.
     * Accepts encrypted QR token, plaintext {@code deviceCode:credentialRef}, or plain {@code deviceCode}.
     */
    public Optional<GpsDevice> resolveFromScan(String rawPayload) {
        if (rawPayload == null || rawPayload.isBlank()) {
            return Optional.empty();
        }
        String trimmed = rawPayload.trim();
        Optional<GpsDevice> fromToken = parseAndValidateQrToken(trimmed);
        if (fromToken.isPresent()) {
            return fromToken;
        }
        String code = trimmed.contains(":")
                ? trimmed.substring(0, trimmed.indexOf(':')).trim()
                : trimmed;
        if (code.isEmpty()) {
            return Optional.empty();
        }
        Optional<GpsDevice> exact = gpsDeviceRepository.findByDeviceCode(code);
        if (exact.isPresent()) {
            return exact;
        }
        return gpsDeviceRepository.findByDeviceCode(code.toUpperCase());
    }
}
