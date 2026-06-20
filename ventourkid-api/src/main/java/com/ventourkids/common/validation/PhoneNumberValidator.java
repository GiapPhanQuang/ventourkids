package com.ventourkids.common.validation;

import com.ventourkids.common.exception.AppException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.regex.Pattern;

/**
 * A validator for checking the validity of phone numbers.
 */
@Component
public class PhoneNumberValidator {
    private static final Pattern E164 = Pattern.compile("^\\+[1-9]\\d{7,14}$");
    private static final Pattern DIGITS = Pattern.compile("^\\d+$");

    /**
     * Validates the given phone number against the E.164 format.
     *
     * @param phoneNumber the phone number to be validated
     * @return the normalized phone number if valid
     * @throws AppException if the phone number is not valid E.164
     */
    public String requireE164(String phoneNumber) {
        String normalized = normalize(phoneNumber);
        if (!E164.matcher(normalized).matches()) {
            throw new AppException("AUTH_PHONE_INVALID", "Phone number is not valid E.164", HttpStatus.BAD_REQUEST);
        }
        return normalized;
    }

    /**
     * Normalizes the given phone number to E.164 format.
     *
     * @param phoneNumber the phone number to be normalized
     * @return the normalized phone number
     */
    private String normalize(String phoneNumber) {
        String value = phoneNumber == null ? "" : phoneNumber.trim();
        value = value.replaceAll("[\\s().-]", "");
        if (value.startsWith("00")) {
            value = "+" + value.substring(2);
        }
        if (value.startsWith("+")) {
            return value;
        }
        if (!DIGITS.matcher(value).matches()) {
            return value;
        }
        if (value.startsWith("0") && value.length() >= 9 && value.length() <= 11) {
            return "+84" + value.substring(1);
        }
        if (value.startsWith("84") && value.length() >= 10 && value.length() <= 12) {
            return "+" + value;
        }
        return value;
    }
}
