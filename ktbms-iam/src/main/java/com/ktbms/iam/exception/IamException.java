package com.ktbms.iam.exception;

import org.springframework.http.HttpStatus;

/**
 * Base exception for all IAM domain errors.
 * Each instance carries an IAM error code (e.g. "IAM-001") for message lookup.
 */
public class IamException extends RuntimeException {

    private final String errorCode;
    private final HttpStatus httpStatus;

    public IamException(String errorCode, String message, HttpStatus httpStatus) {
        super(message);
        this.errorCode  = errorCode;
        this.httpStatus = httpStatus;
    }

    public String getErrorCode()   { return errorCode; }
    public HttpStatus getHttpStatus() { return httpStatus; }

    // ─── Common factory methods ──────────────────────────────────────────────

    /** IAM-001: email/phone already registered (UC-AUTH-01 E1). */
    public static IamException duplicateIdentifier() {
        return new IamException("IAM-001",
            "Email or phone number is already registered.", HttpStatus.CONFLICT);
    }

    /** IAM-002: invalid credentials (UC-AUTH-02 E1 → MSG05). */
    public static IamException invalidCredentials() {
        return new IamException("IAM-002",
            "Username or password is incorrect.", HttpStatus.UNAUTHORIZED);
    }

    /** IAM-003: account not found. */
    public static IamException accountNotFound() {
        return new IamException("IAM-003",
            "Account not found.", HttpStatus.NOT_FOUND);
    }

    /** IAM-004: invitation token invalid or expired (UC-AUTH-01 E3). */
    public static IamException invalidInvitationToken() {
        return new IamException("IAM-004",
            "Invitation token is invalid or expired.", HttpStatus.BAD_REQUEST);
    }

    /** IAM-005: external OAuth provider unavailable (UC-AUTH-01 E4). */
    public static IamException oauthProviderUnavailable(String provider) {
        return new IamException("IAM-005",
            "Authentication provider '" + provider + "' is currently unavailable.",
            HttpStatus.SERVICE_UNAVAILABLE);
    }

    /** IAM-006: password does not meet policy (UC-AUTH-01 E2). */
    public static IamException passwordPolicyViolation(String detail) {
        return new IamException("IAM-006", detail, HttpStatus.UNPROCESSABLE_ENTITY);
    }

    /** IAM-007: refresh token invalid or expired. */
    public static IamException invalidRefreshToken() {
        return new IamException("IAM-007",
            "Refresh token is invalid or expired.", HttpStatus.UNAUTHORIZED);
    }

    /** IAM-008: admin cannot lock own account (UC-AUTH-03 AF2). */
    public static IamException cannotLockOwnAccount() {
        return new IamException("IAM-008",
            "An admin cannot lock their own account.", HttpStatus.FORBIDDEN);
    }

    /** IAM-009: account is already locked. */
    public static IamException alreadyLocked() {
        return new IamException("IAM-009",
            "Account is already locked.", HttpStatus.CONFLICT);
    }

    /** IAM-010: unauthorized — insufficient role for target account type. */
    public static IamException insufficientPermission() {
        return new IamException("IAM-010",
            "Insufficient permission for this operation.", HttpStatus.FORBIDDEN);
    }

    /** IAM-011: cannot unlock an anonymized account (UC-AUTH-04 E2). */
    public static IamException cannotUnlockAnonymized() {
        return new IamException("IAM-011",
            "Account is anonymized and cannot be reactivated.", HttpStatus.CONFLICT);
    }

    /** IAM-012: session expired during access (UC-AUTH-05 E1). */
    public static IamException sessionExpired() {
        return new IamException("IAM-012",
            "Session expired. Please log in again.", HttpStatus.UNAUTHORIZED);
    }

    /** IAM-013: profile field is not editable (UC-AUTH-06 E2). */
    public static IamException fieldNotEditable(String field) {
        return new IamException("IAM-013",
            "Field '" + field + "' is not editable.", HttpStatus.FORBIDDEN);
    }

    /** IAM-014: account is locked/blocked (BR-14 → ADR-002). */
    public static IamException accountBlocked(String status) {
        return new IamException("IAM-014",
            "Account is " + status + ". Access denied.", HttpStatus.FORBIDDEN);
    }

    /** IAM-015: duplicate anonymization request (UC-AUTH-07 E1). */
    public static IamException duplicateAnonymizationRequest() {
        return new IamException("IAM-015",
            "A pending anonymization request already exists for this account.",
            HttpStatus.CONFLICT);
    }

    /** IAM-016: legal hold — cannot anonymize (BR-71). */
    public static IamException legalHoldActive() {
        return new IamException("IAM-016",
            "Account is under legal hold. Anonymization is blocked.",
            HttpStatus.CONFLICT);
    }
}
