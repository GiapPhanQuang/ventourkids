package com.ventourkids.features.parent.dto;

/**
 * Response from the invitation accept endpoint.
 * Contains a short-lived challenge JWT and display fields for the set-password UI.
 */
public record AcceptInvitationResponse(
        /** Short-lived challenge JWT (typ=INVITE_SET_PASSWORD). */
        String challengeToken,
        /** Challenge TTL in seconds. */
        long expiresInSeconds,
        /** Masked phone number, e.g. "****4567", for UX display. */
        String phoneNumberMasked,
        /** Account display name if known. */
        String fullName
) {}
