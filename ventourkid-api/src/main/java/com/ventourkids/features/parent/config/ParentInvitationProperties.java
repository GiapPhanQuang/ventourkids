package com.ventourkids.features.parent.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

/**
 * Configuration properties for the parent invitation feature.
 * Controls token TTL, SMS template, and batch limits.
 */
@ConfigurationProperties(prefix = "app.parent-invitation")
public record ParentInvitationProperties(
        /** Invitation link TTL in hours (default 72). */
        int ttlHours,
        /** Challenge JWT TTL in seconds for set-password flow (default 900 = 15 min). */
        long challengeTtlSeconds,
        /** Number of random bytes for raw token generation (default 32). */
        int tokenBytes,
        /** Max roster IDs per single invite request. */
        int maxRosterIdsPerRequest,
        /** Minimum seconds between resend calls for the same account+plan. */
        long resendCooldownSeconds,
        /** Public base URL used to build the invitation deep link. */
        String publicBaseUrl,
        /** SMS template for guardian (Track A); use {url} as placeholder. */
        String smsTemplate,
        /** SMS template for field adult (Track B); use {url} as placeholder. */
        String fieldSmsTemplate,
        /**
         * When true, SMS substitutes a carrier-safe URL (no scheme; dots spaced as {@code host . tld}).
         * Real accept URL is unchanged; user removes spaces then opens in browser/app.
         */
        boolean smsObfuscateUrl
) {
    /**
     * Build the guardian (Track A) SMS message by substituting the invitation URL.
     */
    public String buildSmsMessage(String invitationUrl) {
        return resolveTemplate(smsTemplate).replace("{url}", urlForSms(invitationUrl));
    }

    /**
     * Build the field-adult (Track B) SMS message by substituting the invitation URL.
     */
    public String buildFieldSmsMessage(String invitationUrl) {
        return resolveTemplate(fieldSmsTemplate).replace("{url}", urlForSms(invitationUrl));
    }

    private static String resolveTemplate(String template) {
        return StringUtils.hasText(template) ? template : "{url}";
    }

    /**
     * Build the full invitation URL for the given raw token.
     */
    public String buildInvitationUrl(String rawToken) {
        String base = publicBaseUrl.endsWith("/") ? publicBaseUrl.substring(0, publicBaseUrl.length() - 1) : publicBaseUrl;
        return base + "/invite/" + rawToken;
    }

    private String urlForSms(String invitationUrl) {
        if (!smsObfuscateUrl || !StringUtils.hasText(invitationUrl)) {
            return invitationUrl;
        }
        return obfuscateUrlForSms(invitationUrl);
    }

    /**
     * Carrier-friendly form: drop {@code http(s)://} and space host dots
     * ({@code app.example.com/path} → {@code app . example . com/path}).
     */
    static String obfuscateUrlForSms(String invitationUrl) {
        String bare = invitationUrl.trim()
                .replaceFirst("(?i)^https?://", "");
        int slash = bare.indexOf('/');
        String host = slash < 0 ? bare : bare.substring(0, slash);
        String path = slash < 0 ? "" : bare.substring(slash);
        return host.replace(".", " . ") + path;
    }
}
