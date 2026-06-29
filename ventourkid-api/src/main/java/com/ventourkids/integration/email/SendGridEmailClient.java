package com.ventourkids.integration.email;

import com.sendgrid.Method;
import com.sendgrid.Request;
import com.sendgrid.Response;
import com.sendgrid.SendGrid;
import com.sendgrid.helpers.mail.Mail;
import com.sendgrid.helpers.mail.objects.Content;
import com.sendgrid.helpers.mail.objects.Email;
import com.ventourkids.common.exception.AppException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.IOException;

@Component
public class SendGridEmailClient implements EmailClient {
    private static final Logger log = LoggerFactory.getLogger(SendGridEmailClient.class);

    private final EmailProperties properties;

    public SendGridEmailClient(EmailProperties properties) {
        this.properties = properties;
    }

    @Override
    public void sendOtp(String email, String otpCode) {
        String apiKey = properties.sendgrid().apiKey();
        if (!StringUtils.hasText(apiKey)) {
            throw new AppException(
                    "AUTH_EMAIL_PROVIDER_NOT_CONFIGURED",
                    "Email provider is not configured",
                    HttpStatus.BAD_GATEWAY
            );
        }

        try {
            log.info("Sending registration OTP email to {} with SendGrid", maskEmail(email));
            SendGrid sendGrid = new SendGrid(apiKey);
            String dataResidency = properties.sendgrid().resolvedDataResidency();
            if (StringUtils.hasText(dataResidency)) {
                sendGrid.setDataResidency(dataResidency);
            }

            Request request = new Request();
            request.setMethod(Method.POST);
            request.setEndpoint("mail/send");
            request.setBody(buildMail(email, otpCode).build());

            Response response = sendGrid.api(request);
            if (response.getStatusCode() < 200 || response.getStatusCode() >= 300) {
                log.warn(
                        "SendGrid rejected OTP email for {} with status {} and body {}",
                        maskEmail(email),
                        response.getStatusCode(),
                        response.getBody()
                );
                throw sendGridFailure(response);
            }
            log.info("Registration OTP email accepted by SendGrid for {}", maskEmail(email));
        } catch (IOException | IllegalArgumentException exception) {
            log.warn("SendGrid OTP email request failed for {}", maskEmail(email), exception);
            throw new AppException("AUTH_OTP_SEND_FAILED", "Email provider request failed", HttpStatus.BAD_GATEWAY);
        }
    }

    private Mail buildMail(String email, String otpCode) {
        Email from = new Email(properties.otp().resolvedFrom(), properties.otp().resolvedFromName());
        Email to = new Email(email);
        Content content = new Content("text/plain", buildOtpMessage(otpCode));
        return new Mail(from, properties.otp().resolvedSubject(), to, content);
    }

    private AppException sendGridFailure(Response response) {
        String body = response.getBody();
        if (response.getStatusCode() == 403
                && body != null
                && body.toLowerCase().contains("verified sender identity")) {
            return new AppException(
                    "AUTH_EMAIL_SENDER_NOT_VERIFIED",
                    "Configured sender email is not verified in SendGrid",
                    HttpStatus.BAD_GATEWAY
            );
        }
        return new AppException("AUTH_OTP_SEND_FAILED", "Email provider request failed", HttpStatus.BAD_GATEWAY);
    }

    private String buildOtpMessage(String otpCode) {
        String template = properties.otp().resolvedTextTemplate();
        if (template.contains("%s")) {
            return template.formatted(otpCode);
        }
        return template + " " + otpCode;
    }

    private String maskEmail(String email) {
        if (!StringUtils.hasText(email) || !email.contains("@")) {
            return "***";
        }
        String[] parts = email.split("@", 2);
        String name = parts[0];
        String domain = parts[1];
        String maskedName = name.length() <= 2
                ? "***"
                : name.substring(0, 2) + "***";
        return maskedName + "@" + domain;
    }
    @Override
    public void sendSchoolRepApproval(String email) {
        log.info("Sending School Rep Approval email to: {}", email);
        // Implementation here (can use a template ID or plain text)
    }

    @Override
    public void sendSchoolRepRevisionRequest(String email, String reason) {
        log.info("Sending School Rep Revision Request email to: {} with reason: {}", email, reason);
        // Implementation here
    }

    @Override
    public void sendSchoolRepRejection(String email, String reason) {
        log.info("Sending School Rep Rejection email to: {} with reason: {}", email, reason);
        // Implementation here
    }
}
