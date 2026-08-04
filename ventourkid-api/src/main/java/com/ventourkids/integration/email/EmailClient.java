package com.ventourkids.integration.email;

public interface EmailClient {
    void sendOtp(String email, String otpCode);
    default void sendPasswordResetOtp(String email, String otpCode) {
        sendOtp(email, otpCode);
    }
    default void sendConsentInvitation(String email, String studentName, String tourName, String consentUrl) {
        throw new UnsupportedOperationException("Consent invitation email is not supported");
    }

    /** Account activation invite (parent guardian / field adult). */
    default void sendAccountInvitation(String email, String inviteUrl, String inviteKind) {
        throw new UnsupportedOperationException("Account invitation email is not supported");
    }
}
