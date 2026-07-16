package com.ventourkids.features.identity.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.identity.dto.AccountResponse;
import com.ventourkids.features.identity.dto.AuthRequestContext;
import com.ventourkids.features.identity.dto.AuthSessionResponse;
import com.ventourkids.features.identity.dto.AuthTokensResponse;
import com.ventourkids.features.identity.dto.LoginRequest;
import com.ventourkids.features.identity.dto.PasswordResetOtpSendRequest;
import com.ventourkids.features.identity.dto.RefreshTokenRequest;
import com.ventourkids.features.identity.dto.RegisterOtpSendRequest;
import com.ventourkids.features.identity.dto.RegisterRequest;
import com.ventourkids.features.identity.dto.ResetPasswordRequest;
import com.ventourkids.features.identity.dto.GoogleLoginRequest;
import com.ventourkids.features.identity.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Controller for handling authentication-related endpoints.
 */
@Tag(name = "Authentication", description = "Register OTP, register, login and refresh APIs")
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AuthService authService;
    private final boolean cookieSecure;
    private final long refreshCookieMaxAgeSeconds;

    public AuthController(
            AuthService authService,
            @Value("${app.auth.cookie-secure:true}") boolean cookieSecure,
            @Value("${security.jwt.refresh-ttl-seconds:604800}") long refreshCookieMaxAgeSeconds) {
        this.authService = authService;
        this.cookieSecure = cookieSecure;
        this.refreshCookieMaxAgeSeconds = refreshCookieMaxAgeSeconds;
    }

    /**
     * Send a registration OTP by email or SMS based on the identifier.
     *
     * @param request        the request containing an email address or phone number
     * @param servletRequest the HTTP servlet request
     * @return a success response indicating that the OTP was sent
     */
    @Operation(summary = "Send register OTP by email or phone number")
    @PostMapping("/register/otp/send")
    public ApiResponse<Void> sendRegisterOtp(
            @Valid @RequestBody RegisterOtpSendRequest request,
            HttpServletRequest servletRequest) {
        authService.sendRegisterOtp(request, requestContext(servletRequest));
        return ApiResponse.success("OTP sent successfully");
    }

    @Operation(summary = "Send password reset OTP by email")
    @PostMapping("/password-reset/otp/send")
    public ApiResponse<Void> sendPasswordResetOtp(
            @Valid @RequestBody PasswordResetOtpSendRequest request,
            HttpServletRequest servletRequest) {
        authService.sendPasswordResetOtp(request, requestContext(servletRequest));
        return ApiResponse.success("Password reset OTP sent successfully");
    }

    /**
     * Verify the register OTP.
     *
     * @param request the request containing the OTP and verified identifier
     * @return a success response indicating that the OTP was verified
     */
    @Operation(summary = "Register account after OTP verification")
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<AccountResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ApiResponse.success("Account registered successfully", authService.register(request));
    }

    @Operation(summary = "Reset password after OTP verification")
    @PostMapping("/password-reset")
    public ApiResponse<Void> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        authService.resetPassword(request);
        return ApiResponse.success("Password reset successfully");
    }

    /**
     * Login with phone number/email and password.
     *
     * @param request        the login request containing credentials
     * @param servletRequest the HTTP servlet request
     * @param response       the HTTP servlet response
     * @return a success response containing authentication tokens
     */
    @Operation(summary = "Login with phone number/email and password")
    @PostMapping("/login")
    public ApiResponse<AuthTokensResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest servletRequest,
            HttpServletResponse response) {
        AuthTokensResponse tokens = authService.login(request, requestContext(servletRequest));
        setTokenCookies(response, tokens);
        return ApiResponse.success("Login successfully", tokens);
    }

    @Operation(summary = "Login with Google token")
    @PostMapping("/google-login")
    public ApiResponse<AuthTokensResponse> googleLogin(
            @Valid @RequestBody GoogleLoginRequest request,
            HttpServletRequest servletRequest,
            HttpServletResponse response) {
        AuthTokensResponse tokens = authService.googleLogin(request.googleToken(), request.deviceId(), requestContext(servletRequest));
        setTokenCookies(response, tokens);
        return ApiResponse.success("Login successfully", tokens);
    }

    /**
     * Returns the server-validated account and effective permissions for the
     * current access token.
     *
     * @param authentication the authentication created by the JWT filter
     * @return the current session details
     */
    @Operation(summary = "Get current authenticated session")
    @GetMapping("/session")
    public ApiResponse<AuthSessionResponse> session(Authentication authentication) {
        UUID accountId = UUID.fromString(authentication.getName());
        return ApiResponse.success("Session retrieved successfully", authService.getSession(accountId));
    }

    /**
     * Refresh the access token using the refresh token.
     *
     * @param request        the request containing the refresh token (optional)
     * @param authorization  the Authorization header containing the access token
     *                       (optional)
     * @param servletRequest the HTTP servlet request
     * @param response       the HTTP servlet response
     * @return a success response containing new authentication tokens
     */
    @Operation(summary = "Refresh access token")
    @PostMapping("/refresh")
    public ApiResponse<AuthTokensResponse> refresh(
            @RequestBody(required = false) RefreshTokenRequest request,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            HttpServletRequest servletRequest,
            HttpServletResponse response) {
        String refreshToken = (request != null && StringUtils.hasText(request.refreshToken()))
                ? request.refreshToken()
                : extractCookie(servletRequest, "refreshToken");

        if (!StringUtils.hasText(refreshToken)) {
            throw new com.ventourkids.common.exception.AppException("AUTH_REFRESH_MISSING", "Refresh token is missing",
                    HttpStatus.BAD_REQUEST);
        }

        String accessToken = bearerToken(authorization);
        if (accessToken == null)
            accessToken = extractCookie(servletRequest, "accessToken");

        AuthTokensResponse tokens = authService.refresh(refreshToken, accessToken, requestContext(servletRequest));
        setTokenCookies(response, tokens);
        return ApiResponse.success("Token refreshed successfully", tokens);
    }

    /**
     * Logout and clear cookies.
     *
     * @param request        the request containing the refresh token (optional)
     * @param servletRequest the HTTP servlet request
     * @param authorization  the Authorization header containing the access token
     *                       (optional)
     * @param response       the HTTP servlet response
     * @return a success response indicating that the user has been logged out
     */
    @Operation(summary = "Logout and clear cookies")
    @PostMapping("/logout")
    public ApiResponse<Void> logout(
            @RequestBody(required = false) com.ventourkids.features.identity.dto.LogoutRequest request,
            HttpServletRequest servletRequest,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            HttpServletResponse response) {
        String accessToken = bearerToken(authorization);
        if (accessToken == null)
            accessToken = extractCookie(servletRequest, "accessToken");

        String refreshToken = request != null ? request.refreshToken() : extractCookie(servletRequest, "refreshToken");

        authService.logout(accessToken, refreshToken);

        ResponseCookie accessCookie = ResponseCookie.from("accessToken", "")
                .httpOnly(true).secure(cookieSecure).path("/").maxAge(0).sameSite("Strict").build();
        ResponseCookie refreshCookie = ResponseCookie.from("refreshToken", "")
                .httpOnly(true).secure(cookieSecure).path("/").maxAge(0).sameSite("Strict").build();
        response.addHeader(org.springframework.http.HttpHeaders.SET_COOKIE, accessCookie.toString());
        response.addHeader(org.springframework.http.HttpHeaders.SET_COOKIE, refreshCookie.toString());
        return ApiResponse.success("Logged out successfully");
    }

    /**
     * Set the access and refresh token cookies in the HTTP response.
     *
     * @param response the HTTP servlet response
     * @param tokens   the authentication tokens to be set as cookies
     */
    private void setTokenCookies(HttpServletResponse response, AuthTokensResponse tokens) {
        ResponseCookie accessCookie = ResponseCookie.from("accessToken", tokens.accessToken())
                .httpOnly(true).secure(cookieSecure).path("/").maxAge(tokens.expiresIn()).sameSite("Strict").build();
        ResponseCookie refreshCookie = ResponseCookie.from("refreshToken", tokens.refreshToken())
                .httpOnly(true).secure(cookieSecure).path("/").maxAge(refreshCookieMaxAgeSeconds).sameSite("Strict").build();
        response.addHeader(org.springframework.http.HttpHeaders.SET_COOKIE, accessCookie.toString());
        response.addHeader(org.springframework.http.HttpHeaders.SET_COOKIE, refreshCookie.toString());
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

    /**
     * Extract the bearer token from the Authorization header.
     *
     * @param authorization the Authorization header value
     * @return the bearer token, or null if not present
     */
    private String bearerToken(String authorization) {
        if (StringUtils.hasText(authorization) && authorization.startsWith("Bearer ")) {
            return authorization.substring(7);
        }
        return null;
    }
}
