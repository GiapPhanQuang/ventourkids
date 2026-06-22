package com.ventourkids.integration.email;

public interface EmailClient {
    void sendOtp(String email, String otpCode);
}
