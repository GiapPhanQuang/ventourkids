package com.ventourkids.features.tracking.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

@Service
public class DeviceCredentialCryptoService {
    private static final String VERSION = "v1";
    private static final String CIPHER_ALGORITHM = "AES/GCM/NoPadding";
    private static final int KEY_BYTES = 32;
    private static final int IV_BYTES = 12;
    private static final int GCM_TAG_BITS = 128;

    private final String encryptionKey;
    private final SecureRandom secureRandom = new SecureRandom();

    public DeviceCredentialCryptoService(@Value("${app.encryption-key:}") String encryptionKey) {
        this.encryptionKey = encryptionKey;
    }

    public String encrypt(String plainSecret) {
        if (plainSecret == null || plainSecret.isBlank()) {
            throw new IllegalArgumentException("Device credential secret cannot be blank");
        }
        SecretKeySpec keySpec = keySpec();
        try {
            byte[] iv = new byte[IV_BYTES];
            secureRandom.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(CIPHER_ALGORITHM);
            cipher.init(Cipher.ENCRYPT_MODE, keySpec, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(plainSecret.getBytes(StandardCharsets.UTF_8));
            return VERSION + ":"
                    + Base64.getUrlEncoder().withoutPadding().encodeToString(iv) + ":"
                    + Base64.getUrlEncoder().withoutPadding().encodeToString(encrypted);
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to encrypt device credential", exception);
        }
    }

    public String decrypt(String encryptedSecret) {
        String[] parts = encryptedSecret == null ? new String[0] : encryptedSecret.split(":");
        if (parts.length != 3 || !VERSION.equals(parts[0])) {
            throw new IllegalStateException("Device credential secret has an invalid format");
        }
        SecretKeySpec keySpec = keySpec();
        try {
            byte[] iv = Base64.getUrlDecoder().decode(parts[1]);
            byte[] encrypted = Base64.getUrlDecoder().decode(parts[2]);
            Cipher cipher = Cipher.getInstance(CIPHER_ALGORITHM);
            cipher.init(Cipher.DECRYPT_MODE, keySpec, new GCMParameterSpec(GCM_TAG_BITS, iv));
            return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to decrypt device credential", exception);
        }
    }

    private SecretKeySpec keySpec() {
        if (encryptionKey == null || encryptionKey.isBlank()) {
            throw new IllegalStateException("APP_ENCRYPTION_KEY must be configured as base64-encoded 32 bytes");
        }
        byte[] key;
        try {
            key = Base64.getDecoder().decode(encryptionKey.trim());
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("APP_ENCRYPTION_KEY must be valid base64", exception);
        }
        if (key.length != KEY_BYTES) {
            throw new IllegalStateException("APP_ENCRYPTION_KEY must decode to exactly 32 bytes");
        }
        return new SecretKeySpec(key, "AES");
    }
}
