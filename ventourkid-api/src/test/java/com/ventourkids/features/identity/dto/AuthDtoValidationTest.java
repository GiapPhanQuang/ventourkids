package com.ventourkids.features.identity.dto;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class AuthDtoValidationTest {
    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    @Test
    void loginAcceptsNormalEmailPasswordAndOptionalDevice() {
        LoginRequest request = new LoginRequest("parent@example.com", "P@ssw0rd123", "mobile-device-1");

        assertThat(validator.validate(request)).isEmpty();
    }

    @Test
    void loginAllowsMissingDeviceIdBoundary() {
        LoginRequest request = new LoginRequest("0901234567", "P@ssw0rd123", null);

        assertThat(validator.validate(request)).isEmpty();
    }

    @Test
    void loginRejectsBlankIdentifierAndPasswordAbnormal() {
        LoginRequest request = new LoginRequest(" ", "", "mobile-device-1");

        assertThat(violatedProperties(request)).containsExactlyInAnyOrder("identifier", "password");
    }

    @Test
    void registerAcceptsSixDigitOtpAndMaxLengthNameBoundary() {
        RegisterRequest request = new RegisterRequest(
                "parent@example.com",
                "A".repeat(120),
                "P@ssw0rd123",
                "P@ssw0rd123",
                "123456",
                true,
                "PARENT");

        assertThat(validator.validate(request)).isEmpty();
    }

    @Test
    void registerRejectsInvalidOtpAndMissingTermsAbnormal() {
        RegisterRequest request = new RegisterRequest(
                "parent@example.com",
                "Parent User",
                "P@ssw0rd123",
                "",
                "12345",
                false,
                "PARENT");

        assertThat(violatedProperties(request)).containsExactlyInAnyOrder("confirmPassword", "otpCode", "termsAccepted");
    }

    @Test
    void googleLoginRequiresTokenAndDeviceId() {
        GoogleLoginRequest request = new GoogleLoginRequest(" ", "");

        assertThat(violatedProperties(request)).containsExactlyInAnyOrder("googleToken", "deviceId");
    }

    @Test
    void refreshTokenRejectsBlankToken() {
        RefreshTokenRequest request = new RefreshTokenRequest(" ");

        assertThat(violatedProperties(request)).containsExactlyInAnyOrder("refreshToken");
    }

    @Test
    void resetPasswordAcceptsSixDigitOtpAndMatchingPasswordsBoundary() {
        ResetPasswordRequest request = new ResetPasswordRequest(
                "parent@example.com",
                "123456",
                "N3wP@ssword!",
                "N3wP@ssword!");

        assertThat(validator.validate(request)).isEmpty();
    }

    @Test
    void resetPasswordRejectsInvalidEmailBlankPasswordAndOtpFormat() {
        ResetPasswordRequest request = new ResetPasswordRequest(
                "not-an-email",
                "12345",
                "",
                " ");

        assertThat(violatedProperties(request)).containsExactlyInAnyOrder(
                "email", "otpCode", "newPassword", "confirmPassword");
    }

    private Set<String> violatedProperties(Object request) {
        return validator.validate(request).stream()
                .map(ConstraintViolation::getPropertyPath)
                .map(Object::toString)
                .collect(Collectors.toSet());
    }
}
