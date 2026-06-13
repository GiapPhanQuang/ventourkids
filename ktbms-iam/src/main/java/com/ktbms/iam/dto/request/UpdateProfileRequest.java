package com.ktbms.iam.dto.request;

/** UC-AUTH-06: Update own profile allowed fields. */
public record UpdateProfileRequest(
    String displayName,
    String email,
    String phone
) {}
