package com.ventourkids.integration.email;

import com.ventourkids.common.exception.AppException;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.UnsupportedEncodingException;

@Component
public class SmtpEmailClient implements EmailClient {
    private static final Logger log = LoggerFactory.getLogger(SmtpEmailClient.class);

    private final JavaMailSender mailSender;
    private final EmailProperties properties;
    private final OtpEmailTemplate otpEmailTemplate;
    private final String smtpHost;
    private final int smtpPort;
    private final String smtpUsername;

    public SmtpEmailClient(
            JavaMailSender mailSender,
            EmailProperties properties,
            OtpEmailTemplate otpEmailTemplate,
            @Value("${spring.mail.host:}") String smtpHost,
            @Value("${spring.mail.port:587}") int smtpPort,
            @Value("${spring.mail.username:}") String smtpUsername
    ) {
        this.mailSender = mailSender;
        this.properties = properties;
        this.otpEmailTemplate = otpEmailTemplate;
        this.smtpHost = smtpHost;
        this.smtpPort = smtpPort;
        this.smtpUsername = smtpUsername;
    }

    @Override
    public void sendOtp(String email, String otpCode) {
        OtpEmailTemplate.RenderedEmail rendered = otpEmailTemplate.render(otpCode, properties.otp());
        send(email, properties.otp().resolvedSubject(), rendered.plainText(), rendered.html(), "OTP");
    }

    @Override
    public void sendConsentInvitation(String email, String studentName, String tourName, String consentUrl) {
        String subject = "Xác nhận đồng thuận dữ liệu chuyến đi – VentourKids";
        String plain = "Kính gửi phụ huynh, vui lòng xác nhận các lựa chọn dữ liệu cho " + studentName
                + " trong chuyến " + tourName + ": " + consentUrl;
        String html = "<div style=\"font-family:Arial,sans-serif;max-width:620px;margin:auto;color:#173042\">"
                + "<h2 style=\"color:#0c5757\">Xác nhận đồng thuận dữ liệu</h2><p>Kính gửi phụ huynh,</p>"
                + "<p>Vui lòng xem và xác nhận từng mục đích xử lý dữ liệu cho <strong>" + escapeHtml(studentName)
                + "</strong> trong chuyến <strong>" + escapeHtml(tourName) + "</strong>.</p>"
                + "<p><a href=\"" + escapeHtml(consentUrl) + "\" style=\"display:inline-block;background:#0c5757;color:white;padding:12px 20px;border-radius:8px;text-decoration:none\">Mở trang đồng thuận</a></p>"
                + "<p style=\"font-size:12px;color:#64748b\">Link chỉ có hiệu lực cho chuyến đi này và vẫn yêu cầu OTP gửi tới số điện thoại trong roster.</p></div>";
        send(email, subject, plain, html, "consent invitation");
    }

    private void send(String recipient, String subject, String plain, String html, String purpose) {
        validateConfiguration();
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(properties.otp().resolvedFrom(), properties.otp().resolvedFromName());
            helper.setTo(recipient);
            helper.setSubject(subject);
            helper.setText(plain, html);

            log.info("Sending {} email to {} via SMTP {}:{}", purpose, maskEmail(recipient), smtpHost, smtpPort);
            mailSender.send(message);
            log.info("SMTP accepted {} email for {}", purpose, maskEmail(recipient));
        } catch (MessagingException | MailException | UnsupportedEncodingException exception) {
            log.error("SMTP failed to send {} email to {} via {}:{}: {}", purpose, maskEmail(recipient),
                    smtpHost, smtpPort, rootMessage(exception), exception);
            throw new AppException("EMAIL_SMTP_SEND_FAILED", "SMTP email delivery failed", HttpStatus.BAD_GATEWAY);
        }
    }

    private void validateConfiguration() {
        if (!StringUtils.hasText(smtpHost) || !StringUtils.hasText(smtpUsername)) {
            log.error("SMTP is not configured: MAIL_HOST or MAIL_USERNAME is empty");
            throw new AppException("AUTH_EMAIL_PROVIDER_NOT_CONFIGURED", "SMTP email provider is not configured", HttpStatus.BAD_GATEWAY);
        }
    }

    private String escapeHtml(String value) {
        return value == null ? "" : value.replace("&", "&amp;").replace("<", "&lt;")
                .replace(">", "&gt;").replace("\"", "&quot;");
    }

    private String maskEmail(String email) {
        if (!StringUtils.hasText(email) || !email.contains("@")) return "***";
        String[] parts = email.split("@", 2);
        String name = parts[0];
        return (name.length() <= 2 ? "***" : name.substring(0, 2) + "***") + "@" + parts[1];
    }

    private String rootMessage(Throwable exception) {
        Throwable current = exception;
        while (current.getCause() != null) current = current.getCause();
        return StringUtils.hasText(current.getMessage()) ? current.getMessage() : current.getClass().getSimpleName();
    }

    @Override
    public void sendSchoolRepApproval(String email) {
        log.info("School representative approval email is not implemented for {}", maskEmail(email));
    }

    @Override
    public void sendSchoolRepRevisionRequest(String email, String reason) {
        log.info("School representative revision email is not implemented for {}", maskEmail(email));
    }

    @Override
    public void sendSchoolRepRejection(String email, String reason) {
        log.info("School representative rejection email is not implemented for {}", maskEmail(email));
    }
}
