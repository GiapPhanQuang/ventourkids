package com.ventourkids.integration.email;

public interface EmailClient {
    void sendOtp(String email, String otpCode);
    default void sendPasswordResetOtp(String email, String otpCode) {
        sendOtp(email, otpCode);
    }
    void sendSchoolRepApproval(String email);
    void sendSchoolRepRevisionRequest(String email, String reason);
    void sendSchoolRepRejection(String email, String reason);
    default void sendConsentInvitation(String email, String studentName, String tourName, String consentUrl) {
        throw new UnsupportedOperationException("Consent invitation email is not supported");
    }
}
