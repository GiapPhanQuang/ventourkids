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
    private final SmtpSendThrottle smtpSendThrottle;
    private final String smtpHost;
    private final int smtpPort;
    private final String smtpUsername;

    public SmtpEmailClient(
            JavaMailSender mailSender,
            EmailProperties properties,
            OtpEmailTemplate otpEmailTemplate,
            SmtpSendThrottle smtpSendThrottle,
            @Value("${spring.mail.host:}") String smtpHost,
            @Value("${spring.mail.port:587}") int smtpPort,
            @Value("${spring.mail.username:}") String smtpUsername
    ) {
        this.mailSender = mailSender;
        this.properties = properties;
        this.otpEmailTemplate = otpEmailTemplate;
        this.smtpSendThrottle = smtpSendThrottle;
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
        String plain = "Kính gửi phụ huynh, vui lòng xác nhận điều khoản chuyến và đồng thuận điểm danh khuôn mặt cho " + studentName
                + " trong chuyến " + tourName + ": " + consentUrl;
        String html = "<div style=\"font-family:Arial,sans-serif;max-width:620px;margin:auto;color:#173042\">"
                + "<h2 style=\"color:#0c5757\">Xác nhận đồng thuận dữ liệu</h2><p>Kính gửi phụ huynh,</p>"
                + "<p>Vui lòng xác nhận <strong>điều khoản vận hành bắt buộc</strong> (GPS điện thoại HDV, media nội bộ) "
                + "và lựa chọn đồng ý <strong>điểm danh khuôn mặt</strong> cho <strong>" + escapeHtml(studentName)
                + "</strong> trong chuyến <strong>" + escapeHtml(tourName) + "</strong>.</p>"
                + "<p><a href=\"" + escapeHtml(consentUrl) + "\" style=\"display:inline-block;background:#0c5757;color:white;padding:12px 20px;border-radius:8px;text-decoration:none\">Mở trang đồng thuận</a></p>"
                + "<p style=\"font-size:12px;color:#64748b\">Link chỉ có hiệu lực cho chuyến đi này và yêu cầu OTP gửi tới email đã đăng ký.</p></div>";
        send(email, subject, plain, html, "consent invitation");
    }

    @Override
    public void sendAccountInvitation(String email, String inviteUrl, String inviteKind) {
        boolean fieldAdult = "FIELD_ADULT".equalsIgnoreCase(inviteKind);
        String subject = fieldAdult
                ? "Lời mời kích hoạt tài khoản người đi kèm – VentourKids"
                : "Lời mời kích hoạt tài khoản phụ huynh – VentourKids";
        String roleLabel = fieldAdult ? "người đi kèm / giáo viên" : "phụ huynh";
        String plain = "Kính gửi quý vị, vui lòng mở link sau để kích hoạt tài khoản " + roleLabel
                + " VentourKids: " + inviteUrl;
        String html = "<div style=\"font-family:Arial,sans-serif;max-width:620px;margin:auto;color:#173042\">"
                + "<h2 style=\"color:#0c5757\">Kích hoạt tài khoản VentourKids</h2>"
                + "<p>Kính gửi quý vị,</p>"
                + "<p>Bạn được mời tạo tài khoản <strong>" + escapeHtml(roleLabel)
                + "</strong> trên VentourKids để theo dõi chuyến đi của học sinh.</p>"
                + "<p><a href=\"" + escapeHtml(inviteUrl)
                + "\" style=\"display:inline-block;background:#0c5757;color:white;padding:12px 20px;border-radius:8px;text-decoration:none\">Mở link kích hoạt</a></p>"
                + "<p style=\"font-size:12px;color:#64748b\">Nếu nút không hoạt động, dán URL sau vào trình duyệt:<br>"
                + escapeHtml(inviteUrl) + "</p></div>";
        send(email, subject, plain, html, "account invitation");
    }

    @Override
    public void sendFaceEnrollmentReminder(
            String email,
            String tourName,
            String tourDateLabel,
            int daysBefore,
            long missingCount) {
        String safeTour = StringUtils.hasText(tourName) ? tourName : "Tour";
        String datePart = StringUtils.hasText(tourDateLabel) ? " (ngày " + tourDateLabel + ")" : "";
        String subject = "Còn " + daysBefore + " ngày: còn thiếu khuôn mặt – VentourKids";
        String plain = "Tour " + safeTour + datePart + ": còn " + missingCount
                + " học sinh đã đồng thuận khuôn mặt nhưng chưa có dữ liệu. "
                + "Vui lòng nhắc phụ huynh hoặc giáo viên trên xe hỗ trợ đăng ký khuôn mặt trước ngày đi.";
        String html = "<div style=\"font-family:Arial,sans-serif;max-width:620px;margin:auto;color:#173042\">"
                + "<h2 style=\"color:#0c5757\">Nhắc đăng ký khuôn mặt</h2>"
                + "<p>Tour <strong>" + escapeHtml(safeTour) + "</strong>"
                + escapeHtml(datePart) + " còn <strong>" + daysBefore + " ngày</strong>.</p>"
                + "<p>Hiện còn <strong>" + missingCount
                + "</strong> học sinh đã đồng thuận điểm danh khuôn mặt nhưng chưa có dữ liệu khuôn mặt.</p>"
                + "<p>Vui lòng nhắc phụ huynh hoàn tất enroll, hoặc giáo viên trên xe hỗ trợ lấy khuôn mặt hộ "
                + "(chỉ với học sinh đã đồng thuận).</p>"
                + "<p style=\"font-size:12px;color:#64748b\">Email tự động từ VentourKids — D-"
                + daysBefore + ".</p></div>";
        send(email, subject, plain, html, "face enrollment reminder");
    }

    @Override
    public void sendFaceEnrollmentParentReminder(
            String email,
            String tourName,
            String tourDateLabel,
            int daysBefore) {
        String safeTour = StringUtils.hasText(tourName) ? tourName : "Tour";
        String datePart = StringUtils.hasText(tourDateLabel) ? " (ngày " + tourDateLabel + ")" : "";
        String subject = "Còn " + daysBefore + " ngày: hoàn tất đăng ký khuôn mặt cho con – VentourKids";
        String plain = "Tour " + safeTour + datePart + " còn " + daysBefore
                + " ngày. Con bạn đã đồng thuận điểm danh khuôn mặt nhưng chưa có dữ liệu khuôn mặt. "
                + "Vui lòng mở app VentourKids để hoàn tất đăng ký khuôn mặt trước ngày đi.";
        String html = "<div style=\"font-family:Arial,sans-serif;max-width:620px;margin:auto;color:#173042\">"
                + "<h2 style=\"color:#0c5757\">Nhắc đăng ký khuôn mặt cho con</h2>"
                + "<p>Tour <strong>" + escapeHtml(safeTour) + "</strong>"
                + escapeHtml(datePart) + " còn <strong>" + daysBefore + " ngày</strong>.</p>"
                + "<p>Con bạn đã <strong>đồng thuận</strong> điểm danh khuôn mặt nhưng "
                + "<strong>chưa có dữ liệu khuôn mặt</strong> trên hệ thống.</p>"
                + "<p>Vui lòng mở app VentourKids → đăng ký khuôn mặt (5 góc) trước ngày khởi hành.</p>"
                + "<p style=\"font-size:12px;color:#64748b\">Email tự động từ VentourKids — D-"
                + daysBefore + ".</p></div>";
        send(email, subject, plain, html, "face enrollment parent reminder");
    }

    @Override
    public void sendTourAssignmentNotice(String email, String tourName, String tourDateLabel) {
        String safeTour = StringUtils.hasText(tourName) ? tourName : "Tour";
        String datePart = StringUtils.hasText(tourDateLabel) ? " (ngày " + tourDateLabel + ")" : "";
        String subject = "Bạn được phân công hướng dẫn chuyến đi – VentourKids";
        String plain = "Kính gửi HDV, bạn đã được phân công hướng dẫn chuyến " + safeTour + datePart
                + ". Kế hoạch vận hành đã sẵn sàng — vui lòng mở app VentourKids để xem lịch trình và chuẩn bị.";
        String html = "<div style=\"font-family:Arial,sans-serif;max-width:620px;margin:auto;color:#173042\">"
                + "<h2 style=\"color:#0c5757\">Phân công hướng dẫn viên</h2>"
                + "<p>Kính gửi quý hướng dẫn viên,</p>"
                + "<p>Bạn được phân công hướng dẫn chuyến <strong>" + escapeHtml(safeTour) + "</strong>"
                + escapeHtml(datePart) + ".</p>"
                + "<p>Kế hoạch vận hành đã ở trạng thái <strong>Sẵn sàng</strong>. "
                + "Vui lòng mở app VentourKids để xem lịch trình và chuẩn bị trước ngày đi.</p>"
                + "<p style=\"font-size:12px;color:#64748b\">Email tự động từ VentourKids.</p></div>";
        send(email, subject, plain, html, "tour assignment notice");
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
        String safeTour = StringUtils.hasText(tourName) ? tourName : "Tour";
        String datePart = StringUtils.hasText(tourDateLabel) ? " (ngày " + tourDateLabel + ")" : "";
        String hint = StringUtils.hasText(assignmentHint)
                ? assignmentHint.trim()
                : "Bạn được giao phụ trách một booking mới.";
        String safeSchool = StringUtils.hasText(schoolName) ? schoolName : "Nhà trường";

        String subject = "Bạn được giao phụ trách booking " + safeTour + " – VentourKids";
        String plain = "Kính gửi nhân viên kinh doanh,\n\n"
                + hint + "\n\n"
                + "Booking: " + safeTour + datePart + "\n"
                + "Nhà trường: " + safeSchool + "\n"
                + contactLine("Địa chỉ", schoolAddress)
                + contactLine("SĐT trường", schoolPhone)
                + contactLine("Email trường", schoolEmail)
                + contactLine("Người đại diện", schoolRepName)
                + contactLine("SĐT đại diện", schoolRepPhone)
                + contactLine("Email đại diện", schoolRepEmail)
                + "\nVui lòng đăng nhập VentourKids để tiếp tục tư vấn.";

        String html = "<div style=\"font-family:Arial,sans-serif;max-width:620px;margin:auto;color:#173042;line-height:1.5\">"
                + "<h2 style=\"color:#0c5757;margin-bottom:8px\">Phân công booking</h2>"
                + "<p>Kính gửi nhân viên kinh doanh,</p>"
                + "<p>" + escapeHtml(hint) + "</p>"
                + "<p>Booking: <strong>" + escapeHtml(safeTour) + "</strong>"
                + escapeHtml(datePart) + ".</p>"
                + "<div style=\"background:#f5f9f9;border:1px solid #d7e6e6;border-radius:8px;padding:14px 16px;margin:16px 0\">"
                + "<p style=\"margin:0 0 8px;font-weight:700;color:#0c5757\">Thông tin nhà trường</p>"
                + "<p style=\"margin:0 0 4px\"><strong>" + escapeHtml(safeSchool) + "</strong></p>"
                + htmlContactRow("Địa chỉ", schoolAddress)
                + htmlContactRow("SĐT trường", schoolPhone)
                + htmlContactRow("Email trường", schoolEmail)
                + htmlContactRow("Người đại diện", schoolRepName)
                + htmlContactRow("SĐT đại diện", schoolRepPhone)
                + htmlContactRow("Email đại diện", schoolRepEmail)
                + "</div>"
                + "<p>Vui lòng đăng nhập VentourKids để xem chi tiết booking và liên hệ nhà trường.</p>"
                + "<p style=\"font-size:12px;color:#64748b\">Email tự động từ VentourKids.</p></div>";
        send(email, subject, plain, html, "booking assigned to sales");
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
        String safeTour = StringUtils.hasText(tourName) ? tourName : "Tour";
        String datePart = StringUtils.hasText(tourDateLabel) ? " (ngày " + tourDateLabel + ")" : "";
        String safeSales = StringUtils.hasText(salesName) ? salesName : "nhân viên tư vấn";
        String subject = firstAssign
                ? "Đã phân công nhân viên tư vấn – VentourKids"
                : "Nhân viên tư vấn của bạn đã thay đổi – VentourKids";
        String intro = firstAssign
                ? "Booking " + safeTour + datePart + " đã được phân công cho nhân viên tư vấn phụ trách."
                : "Booking " + safeTour + datePart + " đã được chuyển sang nhân viên tư vấn mới.";

        String plain = "Kính gửi quý nhà trường,\n\n"
                + intro + "\n\n"
                + "Nhân viên tư vấn: " + safeSales + "\n"
                + contactLine("Số điện thoại", salesPhone)
                + contactLine("Email", salesEmail)
                + "\nVui lòng đăng nhập VentourKids để theo dõi, hoặc liên hệ trực tiếp nhân viên tư vấn khi cần.";

        String html = "<div style=\"font-family:Arial,sans-serif;max-width:620px;margin:auto;color:#173042;line-height:1.5\">"
                + "<h2 style=\"color:#0c5757;margin-bottom:8px\">"
                + escapeHtml(firstAssign ? "Đã phân công nhân viên tư vấn" : "Nhân viên tư vấn đã thay đổi")
                + "</h2>"
                + "<p>Kính gửi quý nhà trường,</p>"
                + "<p>Booking <strong>" + escapeHtml(safeTour) + "</strong>"
                + escapeHtml(datePart) + " "
                + (firstAssign
                        ? "đã được phân công nhân viên tư vấn phụ trách."
                        : "đã được chuyển sang nhân viên tư vấn mới.")
                + "</p>"
                + "<div style=\"background:#f5f9f9;border:1px solid #d7e6e6;border-radius:8px;padding:14px 16px;margin:16px 0\">"
                + "<p style=\"margin:0 0 8px;font-weight:700;color:#0c5757\">Thông tin nhân viên tư vấn</p>"
                + "<p style=\"margin:0 0 4px\"><strong>" + escapeHtml(safeSales) + "</strong></p>"
                + htmlContactRow("Số điện thoại", salesPhone)
                + htmlContactRow("Email", salesEmail)
                + "</div>"
                + "<p>Vui lòng đăng nhập VentourKids để theo dõi booking, hoặc liên hệ trực tiếp nhân viên tư vấn khi cần hỗ trợ.</p>"
                + "<p style=\"font-size:12px;color:#64748b\">Email tự động từ VentourKids.</p></div>";
        send(email, subject, plain, html, "booking sales changed school");
    }

    private static String contactLine(String label, String value) {
        return StringUtils.hasText(value) ? label + ": " + value + "\n" : "";
    }

    private String htmlContactRow(String label, String value) {
        if (!StringUtils.hasText(value)) {
            return "";
        }
        return "<p style=\"margin:0 0 4px\">" + escapeHtml(label) + ": "
                + escapeHtml(value) + "</p>";
    }

    @Override
    public void sendLifecycleNotice(String email, String subject, String heading, String body) {
        String safeHeading = StringUtils.hasText(heading) ? heading.trim() : "Thông báo VentourKids";
        String safeSubject = StringUtils.hasText(subject) ? subject.trim() : safeHeading + " – VentourKids";
        String safeBody = StringUtils.hasText(body) ? body.trim() : "";
        String plain = safeHeading + "\n\n" + safeBody + "\n\nEmail tự động từ VentourKids.";
        String html = "<div style=\"font-family:Arial,sans-serif;max-width:620px;margin:auto;color:#173042;line-height:1.5\">"
                + "<h2 style=\"color:#0c5757;margin-bottom:8px\">" + escapeHtml(safeHeading) + "</h2>"
                + "<p style=\"white-space:pre-wrap;margin:0 0 16px\">" + escapeHtml(safeBody) + "</p>"
                + "<p style=\"font-size:12px;color:#64748b\">Email tự động từ VentourKids.</p></div>";
        send(email, safeSubject, plain, html, "lifecycle notice");
    }

    @Override
    public void sendExistingAccountTourInvite(String email, String tourName, String roleLabel) {
        String safeTour = StringUtils.hasText(tourName) ? tourName : "một chuyến mới";
        String safeRole = StringUtils.hasText(roleLabel) ? roleLabel : "phụ huynh";
        String subject = "Bạn được thêm vào chuyến đi mới – VentourKids";
        String plain = "Kính gửi quý vị, tài khoản " + safeRole + " của bạn đã được liên kết với chuyến "
                + safeTour + ". Vui lòng mở app VentourKids để xem thông tin chuyến đi.";
        String html = "<div style=\"font-family:Arial,sans-serif;max-width:620px;margin:auto;color:#173042\">"
                + "<h2 style=\"color:#0c5757\">Tham gia chuyến đi mới</h2>"
                + "<p>Kính gửi quý vị,</p>"
                + "<p>Tài khoản <strong>" + escapeHtml(safeRole)
                + "</strong> của bạn đã được thêm vào chuyến <strong>" + escapeHtml(safeTour)
                + "</strong> trên VentourKids.</p>"
                + "<p>Vui lòng mở app VentourKids để xem lịch trình, thông báo và theo dõi chuyến đi.</p>"
                + "<p style=\"font-size:12px;color:#64748b\">Bạn không cần kích hoạt lại tài khoản.</p></div>";
        send(email, subject, plain, html, "existing account tour invite");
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
            smtpSendThrottle.awaitTurn();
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

}
