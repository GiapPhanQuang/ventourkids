package com.ventourkids.integration.email;

import com.sendgrid.Method;
import com.sendgrid.Request;
import com.sendgrid.Response;
import com.sendgrid.SendGrid;
import com.sendgrid.helpers.mail.Mail;
import com.sendgrid.helpers.mail.objects.Content;
import com.sendgrid.helpers.mail.objects.Email;
import com.sendgrid.helpers.mail.objects.Personalization;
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
    private final OtpEmailTemplate otpEmailTemplate;

    public SendGridEmailClient(EmailProperties properties, OtpEmailTemplate otpEmailTemplate) {
        this.properties = properties;
        this.otpEmailTemplate = otpEmailTemplate;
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

    @Override
    public void sendConsentInvitation(String email, String studentName, String tourName, String consentUrl) {
        String apiKey = properties.sendgrid().apiKey();
        if (!StringUtils.hasText(apiKey)) {
            throw new AppException("CONSENT_EMAIL_PROVIDER_NOT_CONFIGURED", "Email provider is not configured", HttpStatus.BAD_GATEWAY);
        }
        String subject = "Xác nhận đồng thuận dữ liệu chuyến đi – VentourKids";
        String plain = "Kính gửi phụ huynh, vui lòng xác nhận các lựa chọn dữ liệu cho " + studentName
                + " trong chuyến " + tourName + ": " + consentUrl;
        String html = "<div style=\"font-family:Arial,sans-serif;max-width:620px;margin:auto;color:#173042\">"
                + "<h2 style=\"color:#0c5757\">Xác nhận đồng thuận dữ liệu</h2><p>Kính gửi phụ huynh,</p>"
                + "<p>Vui lòng xem và xác nhận từng mục đích xử lý dữ liệu cho <strong>" + escapeHtml(studentName)
                + "</strong> trong chuyến <strong>" + escapeHtml(tourName) + "</strong>.</p>"
                + "<p><a href=\"" + escapeHtml(consentUrl) + "\" style=\"display:inline-block;background:#0c5757;color:white;padding:12px 20px;border-radius:8px;text-decoration:none\">Mở trang đồng thuận</a></p>"
                + "<p style=\"font-size:12px;color:#64748b\">Link chỉ có hiệu lực cho chuyến đi này và vẫn yêu cầu OTP gửi tới số điện thoại trong roster.</p></div>";
        sendCustomMail(email, subject, plain, html);
    }

    private void sendCustomMail(String email, String subject, String plain, String html) {
        try {
            SendGrid sendGrid = new SendGrid(properties.sendgrid().apiKey());
            Mail mail = new Mail();
            mail.setFrom(new Email(properties.otp().resolvedFrom(), properties.otp().resolvedFromName()));
            mail.setSubject(subject);
            Personalization personalization = new Personalization();
            personalization.addTo(new Email(email));
            mail.addPersonalization(personalization);
            mail.addContent(new Content("text/plain", plain));
            mail.addContent(new Content("text/html", html));
            Request request = new Request();
            request.setMethod(Method.POST); request.setEndpoint("mail/send"); request.setBody(mail.build());
            Response response = sendGrid.api(request);
            if (response.getStatusCode() < 200 || response.getStatusCode() >= 300) throw sendGridFailure(response);
        } catch (IOException exception) {
            throw new AppException("CONSENT_EMAIL_SEND_FAILED", "Email provider request failed", HttpStatus.BAD_GATEWAY);
        }
    }

    private String escapeHtml(String value) {
        return value == null ? "" : value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private Mail buildMail(String email, String otpCode) {
        Email from = new Email(properties.otp().resolvedFrom(), properties.otp().resolvedFromName());
        Email to = new Email(email);
        OtpEmailTemplate.RenderedEmail rendered = otpEmailTemplate.render(otpCode, properties.otp());

        Mail mail = new Mail();
        mail.setFrom(from);
        mail.setSubject(properties.otp().resolvedSubject());

        Personalization personalization = new Personalization();
        personalization.addTo(to);
        mail.addPersonalization(personalization);

        mail.addContent(new Content("text/plain", rendered.plainText()));
        mail.addContent(new Content("text/html", rendered.html()));
        log.info("Prepared OTP email with HTML template image URLs");
        return mail;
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
