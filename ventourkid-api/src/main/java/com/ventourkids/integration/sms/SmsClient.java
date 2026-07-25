package com.ventourkids.integration.sms;

/**
 * Interface for sending SMS messages.
 */
public interface SmsClient {
    /** Send a numeric OTP code using the configured OTP template. */
    void sendOtp(String phoneNumber, String otpCode);

    /**
     * Send an arbitrary text message (e.g. invitation link).
     * The message is sent as-is without any template substitution.
     */
    void sendText(String phoneNumber, String message);
}
