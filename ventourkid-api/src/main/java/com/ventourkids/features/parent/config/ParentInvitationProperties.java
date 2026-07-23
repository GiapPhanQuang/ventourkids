package com.ventourkids.features.parent.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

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
        /** SMS template; use {url} as placeholder for the invitation link. */
        String smsTemplate
) {
    /**
     * Build the full SMS message by substituting the invitation URL.
     */
    public String buildSmsMessage(String invitationUrl) {
        return smsTemplate.replace("{url}", invitationUrl);
    }

    /**
     * Build the full invitation URL for the given raw token.
     */
    public String buildInvitationUrl(String rawToken) {
        String base = publicBaseUrl.endsWith("/") ? publicBaseUrl.substring(0, publicBaseUrl.length() - 1) : publicBaseUrl;
        return base + "/invite/" + rawToken;
    }
}
