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

    /** Notify a tour guide they are assigned when the operation plan is READY. */
    default void sendTourAssignmentNotice(
            String email,
            String tourName,
            String tourDateLabel) {
        throw new UnsupportedOperationException("Tour assignment notice email is not supported");
    }

    /**
     * Notify newly assigned sales that they own a booking — include school contact details.
     */
    default void sendBookingAssignedToSalesNotice(
            String email,
            String tourName,
            String tourDateLabel,
            String assignmentHint,
            String schoolName,
            String schoolAddress,
            String schoolPhone,
            String schoolEmail,
            String schoolRepName,
            String schoolRepPhone,
            String schoolRepEmail) {
        throw new UnsupportedOperationException("Booking assigned-to-sales email is not supported");
    }

    /**
     * Notify school rep that their booking has a (new) assigned sales contact — include sales details.
     */
    default void sendBookingSalesChangedSchoolNotice(
            String email,
            String tourName,
            String tourDateLabel,
            boolean firstAssign,
            String salesName,
            String salesPhone,
            String salesEmail) {
        throw new UnsupportedOperationException("Booking sales-changed school email is not supported");
    }

    /**
     * Notify an already-activated parent / field adult that they were linked to a new tour
     * (not an account-activation invite).
     */
    default void sendExistingAccountTourInvite(
            String email,
            String tourName,
            String roleLabel) {
        throw new UnsupportedOperationException("Existing-account tour invite email is not supported");
    }

    /**
     * Decision-milestone transactional mail (proposal rejected, tour confirmed, plan ready, etc.).
     */
    default void sendLifecycleNotice(String email, String subject, String heading, String body) {
        throw new UnsupportedOperationException("Lifecycle notice email is not supported");
    }
}
