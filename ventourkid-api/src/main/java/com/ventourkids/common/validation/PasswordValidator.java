package com.ventourkids.common.validation;

import com.ventourkids.common.exception.AppException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.regex.Pattern;

@Component
public class PasswordValidator {
    private static final int MIN_LENGTH = 8;
    private static final String SPECIAL_CHARACTERS = "!@#$%^&*(),.?\":{}|<>_-+=/\\[];`~";
    private static final Pattern LETTER_PATTERN = Pattern.compile("[A-Za-zÀ-ỹ]");
    private static final Pattern NUMBER_PATTERN = Pattern.compile("\\d");

    public void validate(String password) {
        if (!isValid(password)) {
            throw new AppException(
                    "VALIDATION_FAILED",
                    "Password must be at least 8 characters and contain a letter, number and special character",
                    HttpStatus.BAD_REQUEST
            );
        }
    }

    public boolean isValid(String password) {
        if (password == null || password.length() < MIN_LENGTH) {
            return false;
        }

        boolean hasLetter = LETTER_PATTERN.matcher(password).find();
        boolean hasNumber = NUMBER_PATTERN.matcher(password).find();
        boolean hasSpecialCharacter = password.chars()
                .anyMatch(character -> SPECIAL_CHARACTERS.indexOf(character) >= 0);
        return hasLetter && hasNumber && hasSpecialCharacter;
    }
}
