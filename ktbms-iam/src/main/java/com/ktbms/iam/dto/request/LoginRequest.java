package com.ktbms.iam.dto.request;

/** UC-AUTH-02: Login with email/phone + password or OAuth. */
public record LoginRequest(
    String emailOrPhone,
    String password,
    String oauthProvider,
    String oauthCode,
    String deviceInfo,
    String ipAddress
) {
    @Override
    public String toString() {
        return "LoginRequest{" +
            "emailOrPhone='" + (emailOrPhone != null ? "***" : "null") + '\'' +
            ", password='***'" +
            '}';
    }
}
