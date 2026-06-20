package com.ventourkids.common.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * A utility class for hashing values using the SHA-256 algorithm.
 */
public final class HashUtils {
    private HashUtils() {
    }

    /**
     * Hashes the given value using the SHA-256 algorithm.
     *
     * @param value the value to be hashed
     * @return the hashed value as a hexadecimal string
     * @throws IllegalStateException if SHA-256 is not available
     */
    public static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }
}
