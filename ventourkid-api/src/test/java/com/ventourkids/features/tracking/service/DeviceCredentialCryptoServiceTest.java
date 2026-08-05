package com.ventourkids.features.tracking.service;

import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit test cho {@link DeviceCredentialCryptoService} — sinh/băm/mã hoá/HMAC bí mật thiết bị GPS.
 * Service thuần (không phụ thuộc DB), chỉ nhận master-secret qua constructor.
 */
class DeviceCredentialCryptoServiceTest {

    private final DeviceCredentialCryptoService service =
            new DeviceCredentialCryptoService("unit-test-master-secret-2026");

    @Test
    void generateSecret_isUrlSafeBase64_andUniquePerCall() {
        String a = service.generateSecret();
        String b = service.generateSecret();
        assertThat(a).isNotBlank();
        // url-safe base64 không padding: chỉ [A-Za-z0-9_-]
        assertThat(a).matches("[A-Za-z0-9_-]+");
        assertThat(a).doesNotContain("=", "+", "/");
        assertThat(a).isNotEqualTo(b); // ngẫu nhiên → gần như chắc chắn khác nhau
    }

    @Test
    void hashSecret_isDeterministicSha256Hex() {
        // Vector chuẩn: SHA-256("abc")
        assertThat(service.hashSecret("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
        // Xác định: cùng input → cùng hash, độ dài hex 64
        assertThat(service.hashSecret("secret-x")).isEqualTo(service.hashSecret("secret-x"));
        assertThat(service.hashSecret("secret-x")).hasSize(64);
    }

    @Test
    void encryptThenDecrypt_roundTrips() {
        String plain = "device-secret-abc-123";
        String encrypted = service.encryptSecret(plain);
        assertThat(encrypted).isNotEqualTo(plain);
        assertThat(service.decryptSecret(encrypted)).isEqualTo(plain);
    }

    @Test
    void decryptSecret_garbage_throws() {
        assertThatThrownBy(() -> service.decryptSecret("!!! not base64 !!!"))
                .isInstanceOf(RuntimeException.class);
    }

    @Test
    void verifyHmac_matchesIndependentlyComputedSignature() throws Exception {
        String data = "DEV-1001|10.7|106.6";
        String secret = "shared-secret";
        String signature = hmacHex(data, secret);
        assertThat(service.verifyHmac(data, signature, secret)).isTrue();
        // hex không phân biệt hoa/thường
        assertThat(service.verifyHmac(data, signature.toUpperCase(), secret)).isTrue();
    }

    @Test
    void verifyHmac_wrongSignatureOrSecret_false() {
        assertThat(service.verifyHmac("data", "deadbeef", "secret")).isFalse();
        String sig = "abc";
        assertThat(service.verifyHmac("data", sig, "another-secret")).isFalse();
    }

    private static String hmacHex(String data, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] bytes = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            String hex = Integer.toHexString(0xff & b);
            if (hex.length() == 1) sb.append('0');
            sb.append(hex);
        }
        return sb.toString();
    }
}
