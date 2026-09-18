package com.ventourkids.common.exception;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.ConstraintViolation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;

import java.io.IOException;
import java.util.Locale;
/**
 * A global exception handler that intercepts exceptions thrown by controllers and provides
 * standardized error responses.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private final MessageSource messageSource;

    public GlobalExceptionHandler(MessageSource messageSource) {
        this.messageSource = messageSource;
    }
    /**
     * Handles AppException and returns a structured error response.
     * @param exception
     * @param locale
     * @return
     */
    @ExceptionHandler(AppException.class)
    public ResponseEntity<ErrorResponse> handleAppException(AppException exception, Locale locale) {
        String message = resolve(exception.getCode(), exception.getMessage(), locale);
        return ResponseEntity
                .status(responseStatus(exception.getStatus()))
                .body(ErrorResponse.of(exception.getCode(), message, exception.getStatus(), exception.getDetails()));
    }
    /**
     * Handles validation errors and returns a structured error response.
     * @param exception
     * @param locale
     * @return
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(
            MethodArgumentNotValidException exception, Locale locale, HttpServletRequest request) {
        FieldError fieldError = exception.getBindingResult().getFieldErrors().stream().findFirst().orElse(null);
        // No log at all here previously — a 400 VALIDATION_FAILED gave zero server-side trail to
        // find which field/value actually failed (unlike handleUnknown()'s log.error). Field-level
        // detail only, never the full request body (may carry PII/roster data).
        log.warn("Validation failed on {} {}: field={}, rejectedValue={}, message={}",
                request.getMethod(), request.getRequestURI(),
                fieldError == null ? null : fieldError.getField(),
                fieldError == null ? null : fieldError.getRejectedValue(),
                fieldError == null ? "no field errors" : fieldError.getDefaultMessage());
        String message = fieldError == null
                ? resolve("VALIDATION_FAILED", "Validation failed", locale)
                : resolve(fieldError.getDefaultMessage(), fieldError.getDefaultMessage(), locale);
        return ResponseEntity
                .badRequest()
                .body(ErrorResponse.of("VALIDATION_FAILED", message, HttpStatus.BAD_REQUEST));
    }

    /**
     * Handles constraint violation exceptions and returns a structured error response.
     * @param exception
     * @param locale
     * @return
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ErrorResponse> handleConstraintViolation(
            ConstraintViolationException exception, Locale locale, HttpServletRequest request) {
        log.warn("Constraint violation on {} {}: {}",
                request.getMethod(), request.getRequestURI(),
                exception.getConstraintViolations().stream()
                        .map(v -> v.getPropertyPath() + "=" + v.getInvalidValue() + " (" + v.getMessage() + ")")
                        .reduce((a, b) -> a + "; " + b)
                        .orElse("no violations"));
        String message = exception.getConstraintViolations().stream()
                .findFirst()
                .map(ConstraintViolation::getMessage)
                .map(value -> resolve(value, value, locale))
                .orElseGet(() -> resolve("VALIDATION_FAILED", "Validation failed", locale));
        return ResponseEntity
                .badRequest()
                .body(ErrorResponse.of("VALIDATION_FAILED", message, HttpStatus.BAD_REQUEST));
    }

    @ExceptionHandler(org.springframework.web.bind.MissingServletRequestParameterException.class)
    public ResponseEntity<ErrorResponse> handleMissingRequestParameter(
            org.springframework.web.bind.MissingServletRequestParameterException exception,
            Locale locale) {
        String message = "Required query parameter is missing: " + exception.getParameterName();
        return ResponseEntity
                .badRequest()
                .body(ErrorResponse.of(
                        "VALIDATION_FAILED",
                        resolve("VALIDATION_FAILED", message, locale),
                        HttpStatus.BAD_REQUEST));
    }

    @ExceptionHandler(org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleArgumentTypeMismatch(
            org.springframework.web.method.annotation.MethodArgumentTypeMismatchException exception,
            Locale locale) {
        String message = "Invalid value for parameter: " + exception.getName();
        return ResponseEntity
                .badRequest()
                .body(ErrorResponse.of(
                        "VALIDATION_FAILED",
                        resolve("VALIDATION_FAILED", message, locale),
                        HttpStatus.BAD_REQUEST));
    }

    /**
     * Handles JWT exceptions and returns a structured error response.
     * @param exception
     * @param locale
     * @return
     */
    @ExceptionHandler(io.jsonwebtoken.JwtException.class)
    public ResponseEntity<ErrorResponse> handleJwtException(io.jsonwebtoken.JwtException exception, Locale locale) {
        return ResponseEntity
                .status(HttpStatus.UNAUTHORIZED)
                .body(ErrorResponse.of(
                        "AUTH_INVALID_TOKEN",
                        resolve("AUTH_INVALID_TOKEN", "Invalid authentication token", locale),
                        HttpStatus.UNAUTHORIZED));
    }

    @ExceptionHandler({AccessDeniedException.class, AuthorizationDeniedException.class})
    public ResponseEntity<ErrorResponse> handleAccessDenied(Exception exception, Locale locale) {
        return ResponseEntity
                .status(HttpStatus.FORBIDDEN)
                .body(ErrorResponse.of(
                        "ACCESS_DENIED",
                        resolve("ACCESS_DENIED", "You do not have permission to access this resource", locale),
                        HttpStatus.FORBIDDEN));
    }

    /**
     * Handles max upload size exceeded exception and returns a structured error response.
     * @param exception
     * @param locale
     * @return
     */
    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    public ResponseEntity<ErrorResponse> handleMaxUploadSizeExceeded(org.springframework.web.multipart.MaxUploadSizeExceededException exception, Locale locale) {
        return ResponseEntity
                .status(HttpStatus.PAYLOAD_TOO_LARGE)
                .body(ErrorResponse.of("PAYLOAD_TOO_LARGE", resolve("PAYLOAD_TOO_LARGE", "File size exceeds the maximum permitted limit", locale), HttpStatus.PAYLOAD_TOO_LARGE));
    }

    /**
     * Handles malformed JSON requests (e.g. invalid enum values) and returns a structured error response.
     * @param exception
     * @param locale
     * @return
     */
    @ExceptionHandler(org.springframework.http.converter.HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleHttpMessageNotReadable(
            org.springframework.http.converter.HttpMessageNotReadableException exception,
            Locale locale,
            HttpServletRequest request) {
        // getMostSpecificCause() surfaces the actual Jackson complaint (bad enum value, wrong
        // type for a field, malformed UUID string, ...) instead of the generic wrapper message.
        log.warn("Malformed request body on {} {}: {}",
                request.getMethod(), request.getRequestURI(),
                exception.getMostSpecificCause().getMessage());
        return ResponseEntity
                .badRequest()
                .body(ErrorResponse.of("VALIDATION_FAILED", resolve("VALIDATION_FAILED", "Malformed JSON request or invalid values", locale), HttpStatus.BAD_REQUEST));
    }

    /**
     * Client disconnected mid-stream (SSE tab closed, page refreshed…).
     * Nothing can be written back, so swallow quietly instead of logging a full stack trace.
     */
    @ExceptionHandler(AsyncRequestNotUsableException.class)
    public void handleClientDisconnect(AsyncRequestNotUsableException exception) {
        log.debug("Client disconnected before response completed: {}", exception.getMessage());
    }

    /**
     * Client closed the socket mid-response (tab refresh, navigation, SSE disconnect).
     * Common on Windows: "An established connection was aborted by the software in your host machine".
     */
    @ExceptionHandler(IOException.class)
    public void handleIOException(IOException exception, HttpServletResponse response) {
        if (isBenignClientDisconnect(exception) || response.isCommitted()) {
            log.debug("Client disconnected before response completed: {}", exception.getMessage());
            return;
        }
        log.warn("IO error before response committed: {}", exception.getMessage());
    }

    /**
     * Handles unknown exceptions and returns a structured error response.
     * @param exception
     * @param locale
     * @return
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnknown(Exception exception, Locale locale, HttpServletResponse response) {
        if (isBenignClientDisconnect(exception) || response.isCommitted()) {
            // Streaming response (e.g. text/event-stream) already started — a JSON error body
            // can no longer be written. Typical for SSE connections aborted by the browser.
            log.debug("Exception after response committed (likely client disconnect): {}", exception.toString());
            return null;
        }
        log.error("Unexpected server error", exception);
        return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ErrorResponse.of(
                        "INTERNAL_ERROR",
                        resolve("INTERNAL_ERROR", "Unexpected server error", locale),
                        HttpStatus.INTERNAL_SERVER_ERROR));
    }

    private HttpStatus responseStatus(HttpStatus status) {
        return status;
    }

    private String resolve(String keyOrMessage, String fallback, Locale locale) {
        if (keyOrMessage == null || keyOrMessage.isBlank()) {
            return fallback;
        }
        String key = unwrapMessageKey(keyOrMessage);
        return messageSource.getMessage(key, null, fallback, locale);
    }

    private String unwrapMessageKey(String value) {
        if (value.startsWith("{") && value.endsWith("}") && value.length() > 2) {
            return value.substring(1, value.length() - 1);
        }
        return value;
    }

    static boolean isBenignClientDisconnect(Throwable throwable) {
        for (Throwable current = throwable; current != null; current = current.getCause()) {
            if (current instanceof AsyncRequestNotUsableException) {
                return true;
            }
            String message = current.getMessage();
            if (message == null) {
                continue;
            }
            String lower = message.toLowerCase(Locale.ROOT);
            if (lower.contains("connection reset")
                    || lower.contains("connection was aborted")
                    || lower.contains("broken pipe")
                    || lower.contains("forcibly closed")) {
                return true;
            }
        }
        return false;
    }
}
