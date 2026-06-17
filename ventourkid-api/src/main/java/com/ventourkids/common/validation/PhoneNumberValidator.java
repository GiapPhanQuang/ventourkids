package com.ventourkids.common.validation;

import com.ventourkids.common.exception.AppException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.regex.Pattern;

@Component
public class PhoneNumberValidator {
    private static final Pattern E164 = Pattern.compile("^\\+[1-9]\\d{7,14}$");

    public String requireE164(String phoneNumber) {
        String normalized = phoneNumber == null ? "" : phoneNumber.trim();
        if (!E164.matcher(normalized).matches()) {
            throw new AppException("AUTH_PHONE_INVALID", "Phone number is not valid E.164", HttpStatus.BAD_REQUEST);
        }
        return normalized;
    }
}
