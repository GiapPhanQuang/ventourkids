package com.ventourkids.integration.email;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "email")
public record EmailProperties(
        Otp otp,
        Sendgrid sendgrid
) {
    public Otp otp() {
        return otp == null ? new Otp("", "", "", "") : otp;
    }

    public Sendgrid sendgrid() {
        return sendgrid == null ? new Sendgrid("", "") : sendgrid;
    }

    public record Otp(
            String from,
            String fromName,
            String subject,
            String textTemplate
    ) {
        private static final String DEFAULT_FROM = "no-reply@ventourkids.com";
        private static final String DEFAULT_FROM_NAME = "VentourKids";
        private static final String DEFAULT_SUBJECT = "VentourKids verification code";
        private static final String DEFAULT_TEXT_TEMPLATE = "Your VentourKids verification code is %s.";

        public String resolvedFrom() {
            return from == null || from.isBlank() ? DEFAULT_FROM : from;
        }

        public String resolvedFromName() {
            return fromName == null || fromName.isBlank() ? DEFAULT_FROM_NAME : fromName;
        }

        public String resolvedSubject() {
            return subject == null || subject.isBlank() ? DEFAULT_SUBJECT : subject;
        }

        public String resolvedTextTemplate() {
            return textTemplate == null || textTemplate.isBlank() ? DEFAULT_TEXT_TEMPLATE : textTemplate;
        }
    }

    public record Sendgrid(
            String apiKey,
            String dataResidency
    ) {
        public String resolvedDataResidency() {
            if (dataResidency == null || dataResidency.isBlank()) {
                return "";
            }
            return dataResidency.trim().toLowerCase();
        }
    }
}
