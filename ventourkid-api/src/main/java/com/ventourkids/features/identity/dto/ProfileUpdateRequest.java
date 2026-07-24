package com.ventourkids.features.identity.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

public record ProfileUpdateRequest(
        @Size(max = 120, message = "{validation.fullName.max}")
        String fullName,

        @Email(message = "{validation.email.invalid}")
        @Size(max = 254, message = "{validation.email.max}")
        String email,

        @Size(max = 20, message = "{validation.phone.max}")
        String phoneNumber
) {
}
