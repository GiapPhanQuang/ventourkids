package com.ventourkids.integration.sms;

public interface SmsClient {
    void sendOtp(String phoneNumber, String otpCode);
}
