package com.ventourkids.features.identity.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.dto.AccountResponse;
import com.ventourkids.features.identity.dto.AuthRequestContext;
import com.ventourkids.features.identity.dto.AuthTokensResponse;
import com.ventourkids.features.identity.dto.LoginRequest;
import com.ventourkids.features.identity.dto.LogoutRequest;
import com.ventourkids.features.identity.dto.RefreshTokenRequest;
import com.ventourkids.features.identity.dto.RegisterOtpSendRequest;
import com.ventourkids.features.identity.dto.RegisterRequest;
import com.ventourkids.features.identity.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Authentication", description = "Register email OTP, register, login, refresh and logout APIs")
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AuthService authService;
    private final boolean cookieSecure;

    public AuthController(
            AuthService authService,
            @Value("${app.auth.cookie-secure:true}") boolean cookieSecure
    ) {
        this.authService = authService;
        this.cookieSecure = cookieSecure;
    }

    @Operation(summary = "Send register OTP by email")
    @PostMapping("/register/otp/send")
    public ApiResponse<Void> sendRegisterOtp(
            @Valid @RequestBody RegisterOtpSendRequest request,
            HttpServletRequest servletRequest) {
        authService.sendRegisterOtp(request, requestContext(servletRequest));
        return ApiResponse.success("OTP sent successfully");
    }

    /**
     * Verify the register OTP.
     *
     * @param request        the request containing the OTP and phone number
     * @param servletRequest the HTTP servlet request
     * @return a success response indicating that the OTP was verified
     */
    @Operation(summary = "Register account after OTP verification")
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<AccountResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ApiResponse.success("Account registered successfully", authService.register(request));
    }

    @Operation(summary = "Login with phone number/email and password")
    @PostMapping("/login")
    public ApiResponse<AuthTokensResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest servletRequest,
            HttpServletResponse servletResponse
    ) {
        AuthTokensResponse tokens = authService.login(request, requestContext(servletRequest));
        setTokenCookies(servletResponse, tokens);
        return ApiResponse.success("Login successfully", tokens);
    }

    @Operation(summary = "Refresh access token")
    @PostMapping("/refresh")
    public ApiResponse<AuthTokensResponse> refresh(
            @RequestBody(required = false) RefreshTokenRequest request,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            HttpServletRequest servletRequest,
            HttpServletResponse servletResponse
    ) {
        String refreshToken = request != null && StringUtils.hasText(request.refreshToken())
                ? request.refreshToken()
                : extractCookie(servletRequest, "refreshToken");
        if (!StringUtils.hasText(refreshToken)) {
            throw new AppException("AUTH_REFRESH_INVALID", "Refresh token invalid or expired", HttpStatus.UNAUTHORIZED);
        }

        String oldAccessToken = bearerToken(authorization);
        if (!StringUtils.hasText(oldAccessToken)) {
            oldAccessToken = extractCookie(servletRequest, "accessToken");
        }

        AuthTokensResponse tokens = authService.refresh(refreshToken, oldAccessToken, requestContext(servletRequest));
        setTokenCookies(servletResponse, tokens);
        return ApiResponse.success("Token refreshed successfully", tokens);
    }

    @Operation(summary = "Logout and revoke current session")
    @PostMapping("/logout")
    public ApiResponse<Void> logout(
            @RequestBody(required = false) LogoutRequest request,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            HttpServletRequest servletRequest,
            HttpServletResponse servletResponse
    ) {
        String accessToken = bearerToken(authorization);
        if (!StringUtils.hasText(accessToken)) {
            accessToken = extractCookie(servletRequest, "accessToken");
        }

        String refreshToken = request != null && StringUtils.hasText(request.refreshToken())
                ? request.refreshToken()
                : extractCookie(servletRequest, "refreshToken");
        authService.logout(accessToken, refreshToken);
        clearTokenCookies(servletResponse);
        return ApiResponse.success("Logged out successfully");
    }

    private void setTokenCookies(HttpServletResponse response, AuthTokensResponse tokens) {
        ResponseCookie accessCookie = ResponseCookie.from("accessToken", tokens.accessToken())
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Strict")
                .path("/")
                .maxAge(tokens.expiresIn())
                .build();
        ResponseCookie refreshCookie = ResponseCookie.from("refreshToken", tokens.refreshToken())
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Strict")
                .path("/")
                .maxAge(2_592_000)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, accessCookie.toString());
        response.addHeader(HttpHeaders.SET_COOKIE, refreshCookie.toString());
    }

    private void clearTokenCookies(HttpServletResponse response) {
        ResponseCookie accessCookie = ResponseCookie.from("accessToken", "")
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Strict")
                .path("/")
                .maxAge(0)
                .build();
        ResponseCookie refreshCookie = ResponseCookie.from("refreshToken", "")
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Strict")
                .path("/")
                .maxAge(0)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, accessCookie.toString());
        response.addHeader(HttpHeaders.SET_COOKIE, refreshCookie.toString());
    }

    /**
     * Extract the value of a cookie from the HTTP request.
     *
     * @param request the HTTP servlet request
     * @param name    the name of the cookie to extract
     * @return the value of the cookie, or null if not found
     */
    private String extractCookie(HttpServletRequest request, String name) {
        if (request.getCookies() != null) {
            for (jakarta.servlet.http.Cookie cookie : request.getCookies()) {
                if (name.equals(cookie.getName())) {
                    return cookie.getValue();
                }
            }
        }
        return null;
    }

    /**
     * Create an AuthRequestContext from the HTTP request, extracting the IP address
     * and User-Agent.
     *
     * @param request the HTTP servlet request
     * @return an AuthRequestContext containing the IP address and User-Agent
     */
    private AuthRequestContext requestContext(HttpServletRequest request) {
        String forwardedFor = request.getHeader("X-Forwarded-For");
        String ipAddress = StringUtils.hasText(forwardedFor)
                ? forwardedFor.split(",")[0].trim()
                : request.getRemoteAddr();
        return new AuthRequestContext(ipAddress, request.getHeader("User-Agent"));
    }

    private String extractCookie(HttpServletRequest request, String name) {
        if (request.getCookies() == null) {
            return null;
        }
        for (Cookie cookie : request.getCookies()) {
            if (name.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    private String bearerToken(String authorization) {
        if (StringUtils.hasText(authorization) && authorization.startsWith("Bearer ")) {
            return authorization.substring(7);
        }
        return null;
    }
}
