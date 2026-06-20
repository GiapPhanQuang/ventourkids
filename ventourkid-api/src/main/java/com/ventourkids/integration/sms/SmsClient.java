package com.ventourkids.integration.sms;

/**
 * Interface for sending OTP SMS messages.
 */
public interface SmsClient {
    void sendOtp(String phoneNumber, String otpCode);
}
