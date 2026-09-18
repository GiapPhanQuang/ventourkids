package com.ventourkids.common.validation;

import com.ventourkids.common.exception.AppException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PhoneNumberValidatorTest {
    private final PhoneNumberValidator validator = new PhoneNumberValidator();

    @Test
    void normalizesVietnameseLocalNumbersToE164() {
        assertEquals("+84382458534", validator.requireE164("0382458534"));
        assertEquals("+84382458534", validator.requireE164("84 382 458 534"));
        assertEquals("+84382458534", validator.requireE164("+84 382-458-534"));
        assertEquals("+84382458534", validator.requireE164("0084382458534"));
    }

    @Test
    void keepsValidInternationalE164Numbers() {
        assertEquals("+15863270064", validator.requireE164("+15863270064"));
    }

    @Test
    void rejectsInvalidPhoneNumbers() {
        assertThrows(AppException.class, () -> validator.requireE164("abc"));
        assertThrows(AppException.class, () -> validator.requireE164("12345"));
        assertThrows(AppException.class, () -> validator.requireE164("+0123456789"));
    }

    @Test
    void requireVietnameseMobile_acceptsTenDigitLocalAndPlus84() {
        assertEquals("+84912345678", validator.requireVietnameseMobile("0912345678"));
        assertEquals("+84912345678", validator.requireVietnameseMobile("+84 912 345 678"));
        assertEquals("+84912345678", validator.requireVietnameseMobile("84912345678"));
        assertEquals("+84382458534", validator.requireVietnameseMobile("0382458534"));
    }

    @Test
    void requireVietnameseMobile_rejectsBlankOrNonVnOrWrongLength() {
        assertThrows(AppException.class, () -> validator.requireVietnameseMobile(""));
        assertThrows(AppException.class, () -> validator.requireVietnameseMobile("   "));
        assertThrows(AppException.class, () -> validator.requireVietnameseMobile("091234567"));
        assertThrows(AppException.class, () -> validator.requireVietnameseMobile("09123456789"));
        assertThrows(AppException.class, () -> validator.requireVietnameseMobile("0212345678"));
        assertThrows(AppException.class, () -> validator.requireVietnameseMobile("+15863270064"));
    }
}
