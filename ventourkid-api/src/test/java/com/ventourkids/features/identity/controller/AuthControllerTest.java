package com.ventourkids.features.identity.controller;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.dto.AuthRequestContext;
import com.ventourkids.features.identity.dto.AuthTokensResponse;
import com.ventourkids.features.identity.dto.LoginRequest;
import com.ventourkids.features.identity.dto.LogoutRequest;
import com.ventourkids.features.identity.service.AuthService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthControllerTest {
    @Test
    void tokenCookiesUseConfiguredAccessAndRefreshTtlsWithSecurityFlags() {
        AuthService authService = mock(AuthService.class);
        when(authService.login(eq(new LoginRequest("parent@example.test", "Test@12345", "web")), any(AuthRequestContext.class)))
                .thenReturn(new AuthTokensResponse("access-token", "refresh-token", "Bearer", 3_600));
        AuthController controller = new AuthController(authService, true, 604_800);
        MockHttpServletRequest servletRequest = new MockHttpServletRequest();
        servletRequest.setRemoteAddr("192.0.2.10");
        servletRequest.addHeader("User-Agent", "JUnit");
        MockHttpServletResponse response = new MockHttpServletResponse();

        controller.login(
                new LoginRequest("parent@example.test", "Test@12345", "web"),
                servletRequest,
                response);

        List<String> setCookieHeaders = response.getHeaders(HttpHeaders.SET_COOKIE);
        assertEquals(2, setCookieHeaders.size());
        String accessCookie = findCookie(setCookieHeaders, "accessToken=");
        String refreshCookie = findCookie(setCookieHeaders, "refreshToken=");
        assertTrue(accessCookie.contains("Max-Age=3600"));
        assertTrue(refreshCookie.contains("Max-Age=604800"));
        assertSecurityFlags(accessCookie);
        assertSecurityFlags(refreshCookie);
    }

    @Test
    void refreshWithoutBodyOrCookieRejectsMissingRefreshToken() {
        AuthController controller = new AuthController(mock(AuthService.class), true, 604_800);

        AppException exception = assertThrows(
                AppException.class,
                () -> controller.refresh(
                        null,
                        null,
                        new MockHttpServletRequest(),
                        new MockHttpServletResponse()));

        assertEquals("AUTH_REFRESH_MISSING", exception.getCode());
    }

    @Test
    void refreshUsesCookieRefreshTokenAndBearerAccessTokenThenRotatesCookies() {
        AuthService authService = mock(AuthService.class);
        when(authService.refresh(eq("cookie-refresh"), eq("old-access"), any(AuthRequestContext.class)))
                .thenReturn(new AuthTokensResponse("new-access", "new-refresh", "Bearer", 900));
        AuthController controller = new AuthController(authService, true, 604_800);
        MockHttpServletRequest servletRequest = new MockHttpServletRequest();
        servletRequest.setRemoteAddr("192.0.2.10");
        servletRequest.addHeader("User-Agent", "JUnit");
        servletRequest.setCookies(new Cookie("refreshToken", "cookie-refresh"));
        MockHttpServletResponse response = new MockHttpServletResponse();

        controller.refresh(null, "Bearer old-access", servletRequest, response);

        verify(authService).refresh(eq("cookie-refresh"), eq("old-access"), any(AuthRequestContext.class));
        List<String> setCookieHeaders = response.getHeaders(HttpHeaders.SET_COOKIE);
        assertEquals(2, setCookieHeaders.size());
        assertTrue(findCookie(setCookieHeaders, "accessToken=").contains("new-access"));
        assertTrue(findCookie(setCookieHeaders, "refreshToken=").contains("new-refresh"));
    }

    @Test
    void logoutUsesAuthorizationAndBodyRefreshTokenThenClearsCookies() {
        AuthService authService = mock(AuthService.class);
        AuthController controller = new AuthController(authService, true, 604_800);
        MockHttpServletRequest servletRequest = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        controller.logout(
                new LogoutRequest("refresh-token"),
                servletRequest,
                "Bearer access-token",
                response);

        verify(authService).logout("access-token", "refresh-token");
        List<String> setCookieHeaders = response.getHeaders(HttpHeaders.SET_COOKIE);
        assertEquals(2, setCookieHeaders.size());
        assertTrue(findCookie(setCookieHeaders, "accessToken=").contains("Max-Age=0"));
        assertTrue(findCookie(setCookieHeaders, "refreshToken=").contains("Max-Age=0"));
    }

    private String findCookie(List<String> headers, String prefix) {
        return headers.stream()
                .filter(header -> header.startsWith(prefix))
                .findFirst()
                .orElseThrow();
    }

    private void assertSecurityFlags(String cookie) {
        assertTrue(cookie.contains("Path=/"));
        assertTrue(cookie.contains("Secure"));
        assertTrue(cookie.contains("HttpOnly"));
        assertTrue(cookie.contains("SameSite=Strict"));
    }
}
