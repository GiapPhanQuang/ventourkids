package com.ventourkids.features.contact.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateContactSiteRequest(
        @NotBlank(message = "email is required")
        @Email(message = "email must be valid")
        @Size(max = 200)
        String email,

        @Size(max = 50)
        String phone,

        @NotBlank(message = "address is required")
        @Size(max = 500)
        String address,

        @Size(max = 200)
        String workingHours,

        @Size(max = 200)
        String supportEmail,

        @Size(max = 200)
        String privacyEmail,

        @Size(max = 1000)
        String introText,

        Boolean formEnabled
) {
}
