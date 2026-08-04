package com.ventourkids.integration.email;

public interface EmailClient {
    void sendOtp(String email, String otpCode);
    default void sendPasswordResetOtp(String email, String otpCode) {
        sendOtp(email, otpCode);
    }
    default void sendConsentInvitation(String email, String studentName, String tourName, String consentUrl) {
        throw new UnsupportedOperationException("Consent invitation email is not supported");
    }
}
