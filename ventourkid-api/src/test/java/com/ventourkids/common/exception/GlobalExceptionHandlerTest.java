package com.ventourkids.common.exception;

import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.bind.MissingServletRequestParameterException;

import java.io.IOException;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GlobalExceptionHandlerTest {
    private final GlobalExceptionHandler handler = new GlobalExceptionHandler(new StaticMessageSource());

    @Test
    void appExceptionReturnsUnauthorizedWithOriginalStatusInBody() {
        ResponseEntity<ErrorResponse> response = handler.handleAppException(
                new AppException("AUTH_REFRESH_INVALID", "Refresh token is invalid", HttpStatus.UNAUTHORIZED),
                Locale.ENGLISH);

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(false, response.getBody().success());
        assertEquals("AUTH_REFRESH_INVALID", response.getBody().code());
        assertEquals(401, response.getBody().status());
    }

    @Test
    void appExceptionReturnsForbiddenWithOriginalStatusInBody() {
        ResponseEntity<ErrorResponse> response = handler.handleAppException(
                new AppException("AUTH_ACCOUNT_INACTIVE", "Account is not active", HttpStatus.FORBIDDEN),
                Locale.ENGLISH);

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(403, response.getBody().status());
    }

    @Test
    void appExceptionReturnsInternalServerErrorWithOriginalStatusInBody() {
        ResponseEntity<ErrorResponse> response = handler.handleAppException(
                new AppException("AUTH_EMAIL_PROVIDER_NOT_CONFIGURED", "Email provider is not configured",
                        HttpStatus.INTERNAL_SERVER_ERROR),
                Locale.ENGLISH);

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(500, response.getBody().status());
    }

    @Test
    void appExceptionKeepsBadRequestStatus() {
        ResponseEntity<ErrorResponse> response = handler.handleAppException(
                new AppException("VALIDATION_FAILED", "Validation failed", HttpStatus.BAD_REQUEST),
                Locale.ENGLISH);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(400, response.getBody().status());
    }

    @Test
    void missingQueryParameterReturnsBadRequest() {
        ResponseEntity<ErrorResponse> response = handler.handleMissingRequestParameter(
                new MissingServletRequestParameterException("name", "String"),
                Locale.ENGLISH);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("VALIDATION_FAILED", response.getBody().code());
        assertEquals(400, response.getBody().status());
    }

    @Test
    void authorizationDeniedReturnsForbidden() {
        ResponseEntity<ErrorResponse> response = handler.handleAccessDenied(
                new AuthorizationDeniedException("Access Denied"),
                Locale.ENGLISH);

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("ACCESS_DENIED", response.getBody().code());
        assertEquals(403, response.getBody().status());
    }

    @Test
    void clientAbortIOExceptionIsBenign() {
        IOException exception = new IOException(
                "An established connection was aborted by the software in your host machine");
        assertTrue(GlobalExceptionHandler.isBenignClientDisconnect(exception));
        handler.handleIOException(exception, new MockHttpServletResponse());
    }

    @Test
    void unknownClientAbortDoesNotReturnErrorBody() {
        IOException exception = new IOException(
                "An established connection was aborted by the software in your host machine");
        ResponseEntity<ErrorResponse> response = handler.handleUnknown(
                exception, Locale.ENGLISH, new MockHttpServletResponse());
        assertEquals(null, response);
    }
}
