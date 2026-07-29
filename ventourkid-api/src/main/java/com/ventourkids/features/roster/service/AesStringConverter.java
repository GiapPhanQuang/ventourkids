package com.ventourkids.features.roster.service;

import com.ventourkids.config.SpringEnvironmentHolder;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Encrypts roster PII string fields using AES-GCM with a key supplied by environment.
 */
@Converter
public class AesStringConverter implements AttributeConverter<String, String> {
    private static final String KEY_ENV = "VENTOURKIDS_ROSTER_ENCRYPTION_KEY";
    private static final String KEY_PROPERTY = "roster.encryption.key";
    private static final String LEGACY_KEY_ENV = "APP_ENCRYPTION_KEY";
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static volatile SecretKeySpec cachedKey;
    private static final ThreadLocal<Cipher> CIPHER = ThreadLocal.withInitial(() -> {
        try {
            return Cipher.getInstance("AES/GCM/NoPadding");
        } catch (Exception exception) {
            throw new RosterEncryptionException("AES/GCM cipher is not available", exception);
        }
    });

    /**
     * Encrypts a plaintext attribute before it is written to the database.
     *
     * @param attribute plaintext value
     * @return encrypted Base64 payload
     */
    @Override
    public String convertToDatabaseColumn(String attribute) {
        if (attribute == null || attribute.isBlank()) {
            return null;
        }
        try {
            byte[] iv = new byte[IV_BYTES];
            SECURE_RANDOM.nextBytes(iv);
            Cipher cipher = CIPHER.get();
            cipher.init(Cipher.ENCRYPT_MODE, key(), new GCMParameterSpec(TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(attribute.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(ByteBuffer.allocate(iv.length + encrypted.length)
                    .put(iv)
                    .put(encrypted)
                    .array());
        } catch (Exception exception) {
            throw new RosterEncryptionException("Roster PII encryption failed", exception);
        }
    }

    /**
     * Decrypts an encrypted database payload for application use.
     *
     * @param dbData encrypted Base64 payload
     * @return plaintext value
     */
    @Override
    public String convertToEntityAttribute(String dbData) {
        if (dbData == null || dbData.isBlank()) {
            return null;
        }
        if (!looksLikeEncryptedPayload(dbData)) {
            return dbData;
        }
        try {
            byte[] payload = Base64.getDecoder().decode(dbData);
            ByteBuffer buffer = ByteBuffer.wrap(payload);
            byte[] iv = new byte[IV_BYTES];
            buffer.get(iv);
            byte[] encrypted = new byte[buffer.remaining()];
            buffer.get(encrypted);
            Cipher cipher = CIPHER.get();
            cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(TAG_BITS, iv));
            return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
        } catch (Exception exception) {
            throw new RosterEncryptionException("Roster PII decryption failed", exception);
        }
    }

    private boolean looksLikeEncryptedPayload(String dbData) {
        if (dbData.length() < 24) {
            return false;
        }
        for (int index = 0; index < dbData.length(); index++) {
            if (!isBase64Char(dbData.charAt(index))) {
                return false;
            }
        }
        return true;
    }

    private boolean isBase64Char(char value) {
        return (value >= 'A' && value <= 'Z')
                || (value >= 'a' && value <= 'z')
                || (value >= '0' && value <= '9')
                || value == '+'
                || value == '/'
                || value == '=';
    }

    private SecretKeySpec key() {
        SecretKeySpec key = cachedKey;
        if (key != null) {
            return key;
        }
        String value = firstPresent(
                SpringEnvironmentHolder.getProperty(KEY_PROPERTY),
                SpringEnvironmentHolder.getProperty(KEY_ENV),
                SpringEnvironmentHolder.getProperty(LEGACY_KEY_ENV),
                System.getProperty(KEY_PROPERTY),
                System.getProperty(KEY_ENV),
                System.getProperty(LEGACY_KEY_ENV),
                System.getenv(KEY_ENV),
                System.getenv(LEGACY_KEY_ENV));
        if (value == null || value.isBlank()) {
            throw new RosterEncryptionException("Roster encryption key is not configured", null);
        }
        byte[] keyBytes = Base64.getDecoder().decode(value.trim());
        if (keyBytes.length != 16 && keyBytes.length != 24 && keyBytes.length != 32) {
            throw new RosterEncryptionException("Roster encryption key must decode to 16, 24, or 32 bytes", null);
        }
        SecretKeySpec newKey = new SecretKeySpec(keyBytes, "AES");
        cachedKey = newKey;
        return newKey;
    }

    private String firstPresent(String... candidates) {
        for (String candidate : candidates) {
            if (candidate != null && !candidate.isBlank()) {
                return candidate;
            }
        }
        return null;
    }
}
