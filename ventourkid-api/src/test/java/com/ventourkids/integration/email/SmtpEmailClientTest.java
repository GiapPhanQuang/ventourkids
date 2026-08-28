package com.ventourkids.integration.email;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.javamail.JavaMailSender;

import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SmtpEmailClientTest {
    @Test
    void sendsConsentInvitationThroughConfiguredSmtpSender() throws Exception {
        JavaMailSender sender = mock(JavaMailSender.class);
        when(sender.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));
        EmailProperties.Otp otp = new EmailProperties.Otp(
                "ventourkids@gmail.com", "VentourKids", "OTP", "Mã: %s",
                "", "", "", "", "", "", ""
        );
        SmtpSendThrottle throttle = new SmtpSendThrottle(new EmailProperties(otp, new EmailProperties.Smtp(0, 0, 0), null));
        SmtpEmailClient client = new SmtpEmailClient(
                sender, new EmailProperties(otp, null, null), mock(OtpEmailTemplate.class), throttle,
                "smtp.gmail.com", 587, "ventourkids@gmail.com"
        );

        client.sendConsentInvitation("parent@example.com", "Nguyễn An", "Đà Lạt", "https://example.com/consent/token");

        ArgumentCaptor<MimeMessage> captor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(sender).send(captor.capture());
        MimeMessage message = captor.getValue();
        assertThat(message.getAllRecipients()[0].toString()).isEqualTo("parent@example.com");
        assertThat(message.getFrom()[0].toString()).contains("ventourkids@gmail.com");
        assertThat(message.getSubject()).contains("đồng thuận");
    }

    @Test
    void sendsLifecycleNoticeThroughConfiguredSmtpSender() throws Exception {
        JavaMailSender sender = mock(JavaMailSender.class);
        when(sender.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));
        EmailProperties.Otp otp = new EmailProperties.Otp(
                "ventourkids@gmail.com", "VentourKids", "OTP", "Mã: %s",
                "", "", "", "", "", "", ""
        );
        SmtpSendThrottle throttle = new SmtpSendThrottle(new EmailProperties(otp, new EmailProperties.Smtp(0, 0, 0), null));
        SmtpEmailClient client = new SmtpEmailClient(
                sender, new EmailProperties(otp, null, null), mock(OtpEmailTemplate.class), throttle,
                "smtp.gmail.com", 587, "ventourkids@gmail.com"
        );

        client.sendLifecycleNotice(
                "sale@example.com",
                "Trường đã từ chối đề xuất – VentourKids",
                "Trường đã từ chối đề xuất",
                "Booking Tour Đà Lạt — nhà trường đã từ chối đề xuất. Lý do: Giá cao");

        ArgumentCaptor<MimeMessage> captor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(sender).send(captor.capture());
        MimeMessage message = captor.getValue();
        assertThat(message.getAllRecipients()[0].toString()).isEqualTo("sale@example.com");
        assertThat(message.getSubject()).contains("từ chối đề xuất");
    }
}
