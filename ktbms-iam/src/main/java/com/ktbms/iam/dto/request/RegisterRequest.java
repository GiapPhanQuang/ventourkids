package com.ktbms.iam.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * UC-AUTH-01: Register account request.
 * At least one of email or phone must be provided (validated in service layer).
 */
public record RegisterRequest(
    String email,
    String phone,
    String password,
    @NotBlank @Size(max = 255) String displayName,
    @NotBlank String requestedRole,
    String invitationToken,
    String oauthProvider,
    String oauthCode
) {
    @Override
    public String toString() {
        return "RegisterRequest{" +
            "email='" + (email != null ? "***" : "null") + '\'' +
            ", phone='" + (phone != null ? "***" : "null") + '\'' +
            ", password='***'" +
            ", displayName='" + displayName + '\'' +
            ", requestedRole='" + requestedRole + '\'' +
            '}';
    }
}
