package com.ventourkids.integration.sms;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties for SMS integration.
 */
@ConfigurationProperties(prefix = "sms")
public record SmsProperties(
        String otpTemplate,
        Gateway gateway) {
    private static final String DEFAULT_OTP_TEMPLATE = "VK %s";

    /**
     * Resolves the OTP template to be used for sending OTP messages. If the
     * configured template is null or blank, a default template is returned.
     *
     * @return the resolved OTP template
     */
    public String resolvedOtpTemplate() {
        return otpTemplate == null || otpTemplate.isBlank() ? DEFAULT_OTP_TEMPLATE : otpTemplate;
    }

    /**
     * Resolves the gateway configuration. If the gateway configuration is null,
     * a default Gateway instance with empty URL and token, and a timeout of 30
     * seconds is returned.
     *
     * @return the resolved Gateway configuration
     */
    public Gateway gateway() {
        return gateway == null ? new Gateway("", "", 30) : gateway;
    }

    /**
     * Represents the gateway configuration for the SMS integration.
     *
     * @param url            the URL of the SMS gateway
     * @param token          the authentication token for the SMS gateway
     * @param timeoutSeconds the timeout in seconds for requests to the SMS gateway
     */
    public record Gateway(
            String url,
            String token,
            Integer timeoutSeconds) {
        /**
         * Resolves the timeout in seconds for requests to the SMS gateway. If the
         * configured timeout is null or less than or equal to zero, a default
         * timeout of 30 seconds is returned.
         *
         * @return the resolved timeout in seconds
         */
        public int resolvedTimeoutSeconds() {
            return timeoutSeconds == null || timeoutSeconds <= 0 ? 30 : timeoutSeconds;
        }
    }
}
