package com.ventourkids.common.validation;

import com.ventourkids.common.exception.AppException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PasswordValidatorTest {
    private final PasswordValidator validator = new PasswordValidator();

    @Test
    void acceptsPasswordsFollowingMobileRules() {
        assertDoesNotThrow(() -> validator.validate("password1!"));
        assertDoesNotThrow(() -> validator.validate("PASSWORD1!"));
        assertDoesNotThrow(() -> validator.validate("mậtkhẩu1!"));
    }

    @Test
    void rejectsPasswordsMissingRequiredMobileRules() {
        assertThrows(AppException.class, () -> validator.validate("pass1!"));
        assertThrows(AppException.class, () -> validator.validate("password!"));
        assertThrows(AppException.class, () -> validator.validate("password1"));
        assertThrows(AppException.class, () -> validator.validate("12345678!"));
        assertThrows(AppException.class, () -> validator.validate("密码12345!"));
        assertThrows(AppException.class, () -> validator.validate(null));
    }
}
