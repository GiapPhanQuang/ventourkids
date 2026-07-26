package com.ventourkids.features.parent.dto;

/**
 * Request body for the invitation token acceptance endpoint.
 * The {@code token} is the raw 32-byte URL-safe Base64 token from the SMS link.
 */
public record AcceptInvitationRequest(String token) {}
