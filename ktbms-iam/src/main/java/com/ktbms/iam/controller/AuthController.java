package com.ktbms.iam.controller;

import com.ktbms.iam.dto.request.LoginRequest;
import com.ktbms.iam.dto.request.RefreshTokenRequest;
import com.ktbms.iam.dto.request.RegisterRequest;
import com.ktbms.iam.dto.response.AuthResponse;
import com.ktbms.iam.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

/**
 * Authentication endpoints.
 * UC-AUTH-01: POST /api/v1/auth/register
 * UC-AUTH-02: POST /api/v1/auth/login
 *             POST /api/v1/auth/refresh
 *             POST /api/v1/auth/logout
 */
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    /**
     * UC-AUTH-01: Register account.
     * 201 CREATED on success.
     */
    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@RequestBody @Valid RegisterRequest req) {
        AuthResponse response = authService.register(req);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /**
     * UC-AUTH-02: Login.
     * 200 OK with JWT + refresh token.
     */
    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@RequestBody LoginRequest req) {
        return ResponseEntity.ok(authService.login(req));
    }

    /**
     * Refresh access token using a valid refresh token.
     * 200 OK with new JWT + new refresh token (rotation).
     */
    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(@RequestBody @Valid RefreshTokenRequest req) {
        return ResponseEntity.ok(authService.refresh(req.refreshToken(), req.deviceInfo()));
    }

    /**
     * Logout: revoke the current session.
     * Requires authenticated session (JWT in Authorization header).
     * sessionId passed as path variable for explicit revocation.
     */
    @PostMapping("/logout/{sessionId}")
    public ResponseEntity<Map<String, String>> logout(
        @PathVariable UUID sessionId,
        @RequestAttribute("_iam_user") com.ktbms.iam.domain.entity.User currentUser
    ) {
        authService.logout(sessionId, currentUser.getId());
        return ResponseEntity.ok(Map.of("message", "Logged out successfully."));
    }
}
