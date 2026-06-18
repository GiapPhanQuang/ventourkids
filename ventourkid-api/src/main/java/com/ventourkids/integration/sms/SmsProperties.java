package com.ventourkids.integration.sms;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "sms")
public record SmsProperties(
        String otpTemplate,
        Gateway gateway
) {
    private static final String DEFAULT_OTP_TEMPLATE = "VK %s";

    public String resolvedOtpTemplate() {
        return otpTemplate == null || otpTemplate.isBlank() ? DEFAULT_OTP_TEMPLATE : otpTemplate;
    }

    public Gateway gateway() {
        return gateway == null ? new Gateway("", "", 30) : gateway;
    }

    public record Gateway(
            String url,
            String token,
            Integer timeoutSeconds
    ) {
        public int resolvedTimeoutSeconds() {
            return timeoutSeconds == null || timeoutSeconds <= 0 ? 30 : timeoutSeconds;
        }
    }
}
