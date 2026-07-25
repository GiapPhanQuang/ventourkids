package com.ventourkids.features.parent.dto;

/**
 * Request body for the invitation set-password endpoint.
 */
public record SetInvitationPasswordRequest(
        /** The challenge JWT issued by the accept endpoint. */
        String challengeToken,
        /** The new password chosen by the parent/teacher. */
        String newPassword,
        /** Confirmation — must match newPassword exactly. */
        String confirmPassword
) {}
