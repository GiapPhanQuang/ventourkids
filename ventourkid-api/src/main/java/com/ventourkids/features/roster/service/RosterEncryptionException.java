package com.ventourkids.features.roster.service;

/**
 * Signals that a roster PII field could not be encrypted or decrypted.
 */
public class RosterEncryptionException extends RuntimeException {
    /**
     * Creates an encryption exception.
     *
     * @param message safe exception message without PII
     * @param cause   root cause
     */
    public RosterEncryptionException(String message, Throwable cause) {
        super(message, cause);
    }
}
