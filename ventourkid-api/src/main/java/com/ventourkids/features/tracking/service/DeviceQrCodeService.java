package com.ventourkids.features.tracking.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.EnumMap;
import java.util.Map;

@Service
public class DeviceQrCodeService {
    private static final int QR_SIZE_PX = 256;
    private static final String QR_PAYLOAD_PREFIX = "ventourkids:gps-device:v1:";
    private static final String DATA_URI_PREFIX = "data:image/png;base64,";

    public String payloadFor(String deviceCode) {
        return QR_PAYLOAD_PREFIX + deviceCode;
    }

    public String deviceCodeFrom(String payloadOrDeviceCode) {
        if (payloadOrDeviceCode == null || payloadOrDeviceCode.isBlank()) {
            return payloadOrDeviceCode;
        }
        String normalized = payloadOrDeviceCode.trim();
        if (normalized.startsWith(QR_PAYLOAD_PREFIX)) {
            return normalized.substring(QR_PAYLOAD_PREFIX.length());
        }
        return normalized;
    }

    public String pngDataUriFor(String payload) {
        try {
            Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
            hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
            hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
            hints.put(EncodeHintType.MARGIN, 2);

            BitMatrix bitMatrix = new QRCodeWriter().encode(
                    payload,
                    BarcodeFormat.QR_CODE,
                    QR_SIZE_PX,
                    QR_SIZE_PX,
                    hints);
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(bitMatrix, "PNG", output);
            return DATA_URI_PREFIX + Base64.getEncoder().encodeToString(output.toByteArray());
        } catch (WriterException | IOException exception) {
            throw new IllegalStateException("Could not generate GPS device QR code", exception);
        }
    }
}
