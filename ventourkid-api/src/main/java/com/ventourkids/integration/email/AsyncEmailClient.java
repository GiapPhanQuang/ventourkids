package com.ventourkids.integration.email;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.concurrent.Executor;

/**
 * Fire-and-forget wrapper: API threads enqueue SMTP work and return immediately
 * instead of blocking on Gmail/SMTP round-trips or timeouts.
 */
@Component
@Primary
public class AsyncEmailClient implements EmailClient {
    private static final Logger log = LoggerFactory.getLogger(AsyncEmailClient.class);

    private final SmtpEmailClient delegate;
    private final Executor emailSendExecutor;

    public AsyncEmailClient(SmtpEmailClient delegate, @Qualifier("emailSendExecutor") Executor emailSendExecutor) {
        this.delegate = delegate;
        this.emailSendExecutor = emailSendExecutor;
    }

    @Override
    public void sendOtp(String email, String otpCode) {
        enqueue("OTP", email, () -> delegate.sendOtp(email, otpCode));
    }

    @Override
    public void sendPasswordResetOtp(String email, String otpCode) {
        enqueue("password-reset OTP", email, () -> delegate.sendPasswordResetOtp(email, otpCode));
    }

    @Override
    public void sendConsentInvitation(String email, String studentName, String tourName, String consentUrl) {
        enqueue("consent invitation", email,
                () -> delegate.sendConsentInvitation(email, studentName, tourName, consentUrl));
    }

    @Override
    public void sendAccountInvitation(String email, String inviteUrl, String inviteKind) {
        enqueue("account invitation", email, () -> delegate.sendAccountInvitation(email, inviteUrl, inviteKind));
    }

    @Override
    public void sendFaceEnrollmentReminder(
            String email,
            String tourName,
            String tourDateLabel,
            int daysBefore,
            long missingCount) {
        enqueue("face enrollment reminder", email, () -> delegate.sendFaceEnrollmentReminder(
                email, tourName, tourDateLabel, daysBefore, missingCount));
    }

    @Override
    public void sendFaceEnrollmentParentReminder(
            String email,
            String tourName,
            String tourDateLabel,
            int daysBefore) {
        enqueue("face enrollment parent reminder", email, () -> delegate.sendFaceEnrollmentParentReminder(
                email, tourName, tourDateLabel, daysBefore));
    }

    @Override
    public void sendTourAssignmentNotice(String email, String tourName, String tourDateLabel) {
        enqueue("tour assignment notice", email,
                () -> delegate.sendTourAssignmentNotice(email, tourName, tourDateLabel));
    }

    @Override
    public void sendBookingAssignedToSalesNotice(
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
        enqueue("booking assigned to sales", email, () -> delegate.sendBookingAssignedToSalesNotice(
                email,
                tourName,
                tourDateLabel,
                assignmentHint,
                schoolName,
                schoolAddress,
                schoolPhone,
                schoolEmail,
                schoolRepName,
                schoolRepPhone,
                schoolRepEmail));
    }

    @Override
    public void sendBookingSalesChangedSchoolNotice(
            String email,
            String tourName,
            String tourDateLabel,
            boolean firstAssign,
            String salesName,
            String salesPhone,
            String salesEmail) {
        enqueue("booking sales changed school", email, () -> delegate.sendBookingSalesChangedSchoolNotice(
                email, tourName, tourDateLabel, firstAssign, salesName, salesPhone, salesEmail));
    }

    @Override
    public void sendLifecycleNotice(String email, String subject, String heading, String body) {
        enqueue("lifecycle notice", email, () -> delegate.sendLifecycleNotice(email, subject, heading, body));
    }

    @Override
    public void sendExistingAccountTourInvite(String email, String tourName, String roleLabel) {
        enqueue("existing account tour invite", email,
                () -> delegate.sendExistingAccountTourInvite(email, tourName, roleLabel));
    }

    private void enqueue(String purpose, String email, Runnable sendAction) {
        log.debug("Queued {} email for {}", purpose, maskEmail(email));
        emailSendExecutor.execute(() -> {
            try {
                sendAction.run();
            } catch (RuntimeException exception) {
                log.error("Background {} email to {} failed: {}",
                        purpose, maskEmail(email), safeMessage(exception), exception);
            }
        });
    }

    private static String maskEmail(String email) {
        if (!StringUtils.hasText(email) || !email.contains("@")) {
            return "***";
        }
        String[] parts = email.split("@", 2);
        String local = parts[0];
        String maskedLocal = local.length() <= 2 ? "***" : local.substring(0, 2) + "***";
        return maskedLocal + "@" + parts[1];
    }

    private static String safeMessage(Throwable exception) {
        return StringUtils.hasText(exception.getMessage())
                ? exception.getMessage()
                : exception.getClass().getSimpleName();
    }
}
