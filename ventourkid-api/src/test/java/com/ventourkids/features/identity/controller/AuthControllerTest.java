package com.ventourkids.features.identity.controller;

import com.ventourkids.features.identity.dto.AuthRequestContext;
import com.ventourkids.features.identity.dto.AuthTokensResponse;
import com.ventourkids.features.identity.dto.LoginRequest;
import com.ventourkids.features.identity.service.AuthService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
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
