package com.ktbms.iam.domain.policy;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.regex.Pattern;

/**
 * Password policy validation.
 * IAM-TC-003: weak passwords must be rejected (IAM-006).
 */
@Component
public class PasswordPolicy {

    private final int minLength;
    private final boolean requireUppercase;
    private final boolean requireDigit;
    private final boolean requireSpecial;

    private static final Pattern UPPERCASE = Pattern.compile("[A-Z]");
    private static final Pattern DIGIT     = Pattern.compile("[0-9]");
    private static final Pattern SPECIAL   = Pattern.compile("[^A-Za-z0-9]");

    public PasswordPolicy(
        @Value("${app.security.password.min-length:8}")      int minLength,
        @Value("${app.security.password.require-uppercase:true}") boolean requireUppercase,
        @Value("${app.security.password.require-digit:true}")     boolean requireDigit,
        @Value("${app.security.password.require-special:true}")   boolean requireSpecial
    ) {
        this.minLength        = minLength;
        this.requireUppercase = requireUppercase;
        this.requireDigit     = requireDigit;
        this.requireSpecial   = requireSpecial;
    }

    /**
     * Validate a plaintext password against the configured policy.
     *
     * @param password raw password (never log this value)
     * @throws PasswordPolicyViolationException when policy is not met
     */
    public void validate(String password) {
        if (password == null || password.length() < minLength) {
            throw new PasswordPolicyViolationException(
                "Password must be at least " + minLength + " characters long.");
        }
        if (requireUppercase && !UPPERCASE.matcher(password).find()) {
            throw new PasswordPolicyViolationException(
                "Password must contain at least one uppercase letter.");
        }
        if (requireDigit && !DIGIT.matcher(password).find()) {
            throw new PasswordPolicyViolationException(
                "Password must contain at least one digit.");
        }
        if (requireSpecial && !SPECIAL.matcher(password).find()) {
            throw new PasswordPolicyViolationException(
                "Password must contain at least one special character.");
        }
    }

    /** Inner exception — mapped to IAM-006 by GlobalExceptionHandler. */
    public static class PasswordPolicyViolationException extends RuntimeException {
        public PasswordPolicyViolationException(String msg) { super(msg); }
    }
}
