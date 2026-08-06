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

    /** D-N reminder: consented students still missing face embeddings (sale / ops / teachers). */
    default void sendFaceEnrollmentReminder(
            String email,
            String tourName,
            String tourDateLabel,
            int daysBefore,
            long missingCount) {
        throw new UnsupportedOperationException("Face enrollment reminder email is not supported");
    }

    /** D-N reminder for linked parents of students still missing face embeddings. */
    default void sendFaceEnrollmentParentReminder(
            String email,
            String tourName,
            String tourDateLabel,
            int daysBefore) {
        throw new UnsupportedOperationException("Face enrollment parent reminder email is not supported");
    }
}
