package com.ktbms.iam.exception;

import com.ktbms.iam.domain.policy.PasswordPolicy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;
import java.time.Instant;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Centralised exception → HTTP response mapping.
 * Returns RFC 9457 Problem Detail format.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(IamException.class)
    public ResponseEntity<ProblemDetail> handleIamException(IamException ex) {
        log.debug("IAM domain error [{}]: {}", ex.getErrorCode(), ex.getMessage());
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(ex.getHttpStatus(), ex.getMessage());
        pd.setType(URI.create("https://ktbms.internal/errors/" + ex.getErrorCode().toLowerCase()));
        pd.setTitle(ex.getErrorCode());
        pd.setProperty("timestamp", Instant.now().toString());
        return ResponseEntity.status(ex.getHttpStatus()).body(pd);
    }

    @ExceptionHandler(PasswordPolicy.PasswordPolicyViolationException.class)
    public ResponseEntity<ProblemDetail> handlePasswordPolicy(
        PasswordPolicy.PasswordPolicyViolationException ex
    ) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(
            HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage());
        pd.setTitle("IAM-006");
        pd.setProperty("timestamp", Instant.now().toString());
        return ResponseEntity.unprocessableEntity().body(pd);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> fieldErrors = ex.getBindingResult().getFieldErrors().stream()
            .collect(Collectors.toMap(
                FieldError::getField,
                f -> f.getDefaultMessage() == null ? "invalid" : f.getDefaultMessage(),
                (a, b) -> a
            ));
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(
            HttpStatus.BAD_REQUEST, "Request validation failed.");
        pd.setTitle("VALIDATION_ERROR");
        pd.setProperty("fieldErrors", fieldErrors);
        pd.setProperty("timestamp", Instant.now().toString());
        return ResponseEntity.badRequest().body(pd);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ProblemDetail> handleAccessDenied(AccessDeniedException ex) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(
            HttpStatus.FORBIDDEN, "Access denied.");
        pd.setTitle("ACCESS_DENIED");
        pd.setProperty("timestamp", Instant.now().toString());
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(pd);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleGeneric(Exception ex) {
        log.error("Unhandled exception", ex);
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(
            HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred.");
        pd.setTitle("INTERNAL_ERROR");
        pd.setProperty("timestamp", Instant.now().toString());
        return ResponseEntity.internalServerError().body(pd);
    }
}
