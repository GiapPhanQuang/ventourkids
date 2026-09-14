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
    /** Domestic VN mobile: 10 digits, 03/05/07/08/09. */
    private static final Pattern VN_MOBILE_10 = Pattern.compile("^0[35789]\\d{8}$");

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
     * Vietnamese mobile phone: required, exactly 10 national digits {@code 0[35789]xxxxxxx}.
     * Accepts {@code 0…}, {@code 84…}, {@code +84…}; returns E.164 {@code +84…}.
     */
    public String requireVietnameseMobile(String phoneNumber) {
        if (phoneNumber == null || phoneNumber.isBlank()) {
            throw new AppException(
                    "PHONE_REQUIRED",
                    "Số điện thoại tài xế là bắt buộc",
                    HttpStatus.BAD_REQUEST);
        }
        String national = toVietnameseNationalMobile(phoneNumber);
        if (!VN_MOBILE_10.matcher(national).matches()) {
            throw new AppException(
                    "PHONE_VN_INVALID",
                    "Số điện thoại phải là số di động Việt Nam 10 số (vd: 0912345678)",
                    HttpStatus.BAD_REQUEST);
        }
        return "+84" + national.substring(1);
    }

    /** Strip separators and map +84/84 to leading-0 national form. */
    private String toVietnameseNationalMobile(String phoneNumber) {
        String value = phoneNumber == null ? "" : phoneNumber.trim();
        value = value.replaceAll("[\\s().-]", "");
        if (value.startsWith("00")) {
            value = "+" + value.substring(2);
        }
        if (value.startsWith("+84")) {
            return "0" + value.substring(3);
        }
        if (value.startsWith("84") && value.length() == 11 && DIGITS.matcher(value).matches()) {
            return "0" + value.substring(2);
        }
        return value;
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
