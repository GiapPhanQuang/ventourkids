package com.ventourkids.integration.email;

public interface EmailClient {
    void sendOtp(String email, String otpCode);
    default void sendPasswordResetOtp(String email, String otpCode) {
        sendOtp(email, otpCode);
    }
    void sendSchoolRepApproval(String email);
    void sendSchoolRepRevisionRequest(String email, String reason);
    void sendSchoolRepRejection(String email, String reason);
}
