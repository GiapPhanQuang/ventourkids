package com.ventourkids.management.account.dto;

import com.ventourkids.features.identity.entity.AccountRole;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.util.StringUtils;

public record CreateStaffAccountRequest(
        @Size(max = 254, message = "{validation.email.max}")
        String email,

        @Size(max = 20, message = "{validation.phone.max}")
        String phoneNumber,

        @NotBlank(message = "{validation.fullName.required}")
        @Size(max = 120, message = "{validation.fullName.max}")
        String fullName,

        @NotBlank(message = "{validation.password.required}")
        String password,

        @NotNull(message = "{validation.role.required}")
        AccountRole role
) {
    @AssertTrue(message = "Either email or phone number is required")
    public boolean hasLoginIdentifier() {
        return StringUtils.hasText(email) || StringUtils.hasText(phoneNumber);
    }
}
