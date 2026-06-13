package com.ktbms.iam.service;

import com.ktbms.iam.domain.entity.*;
import com.ktbms.iam.domain.enums.AccountStatus;
import com.ktbms.iam.domain.enums.AuthProvider;
import com.ktbms.iam.domain.policy.AccountStatusPolicy;
import com.ktbms.iam.domain.policy.PasswordPolicy;
import com.ktbms.iam.dto.request.LoginRequest;
import com.ktbms.iam.dto.request.RegisterRequest;
import com.ktbms.iam.dto.response.AuthResponse;
import com.ktbms.iam.exception.IamException;
import com.ktbms.iam.repository.RoleRepository;
import com.ktbms.iam.repository.UserRepository;
import com.ktbms.iam.repository.UserSessionRepository;
import com.ktbms.iam.security.JwtUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.*;

/**
 * Core authentication service.
 * UC-AUTH-01: register, UC-AUTH-02: login, refresh, logout.
 * ADR-001: JWT access + hashed refresh token pair.
 * ADR-003: audit log written in the same transaction.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository       userRepository;
    private final UserSessionRepository sessionRepository;
    private final RoleRepository       roleRepository;
    private final PasswordEncoder      passwordEncoder;
    private final PasswordPolicy       passwordPolicy;
    private final JwtUtil              jwtUtil;
    private final AuditLogService      auditLogService;
    private final com.ktbms.iam.security.AesEncryptionService aesEncryptionService;

    // ─────────────────────────────────────────────────────────────────────────
    // UC-AUTH-01  Register Account
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Register a new account.
     *
     * @throws IamException IAM-001 if identifier already registered
     * @throws IamException IAM-006 if password policy not met
     * @throws IamException IAM-004 if invitation token required but invalid
     */
    @Transactional
    public AuthResponse register(RegisterRequest req) {
        boolean isOAuth = StringUtils.hasText(req.oauthProvider());

        if (!isOAuth) {
            // LOCAL registration: validate identifier uniqueness and password
            if (!StringUtils.hasText(req.email()) && !StringUtils.hasText(req.phone())) {
                throw new IamException("IAM-VAL", "Email or phone is required.", 
                    org.springframework.http.HttpStatus.BAD_REQUEST);
            }

            if (StringUtils.hasText(req.email())) {
                String emailHash = sha256(normalizeEmail(req.email()));
                if (userRepository.existsByEmailHash(emailHash)) {
                    throw IamException.duplicateIdentifier();
                }
            }
            if (StringUtils.hasText(req.phone())) {
                String phoneHash = sha256(normalizePhone(req.phone()));
                if (userRepository.existsByPhoneHash(phoneHash)) {
                    throw IamException.duplicateIdentifier();
                }
            }

            passwordPolicy.validate(req.password());
        }

        // Resolve role (PARENT is default open-registration role; others need invitation)
        Role role = resolveRole(req.requestedRole(), req.invitationToken());

        // Build user entity
        User user = buildUser(req, role, isOAuth);
        userRepository.save(user);

        // Assign role
        UserRole userRole = UserRole.builder()
            .user(user)
            .role(role)
            .build();
        user.getRoles().add(userRole);
        userRepository.save(user);

        // Audit: ADR-003 — same transaction
        auditLogService.log(
            AuditLogService.EVT_ACCOUNT_REGISTERED,
            user.getId(), user.getId(),
            "self-registration",
            null,
            Map.of("role", role.getCode(), "provider", user.getAuthProvider().name())
        );

        return buildAuthResponse(user, role);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // UC-AUTH-02  Login
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Authenticate user and return JWT + refresh token.
     *
     * @throws IamException IAM-002 on invalid credentials
     * @throws IamException IAM-014 when account is blocked (BR-14)
     */
    @Transactional
    public AuthResponse login(LoginRequest req) {
        User user = findByLoginIdentifier(req.emailOrPhone());

        // BR-14 / ADR-002: block if status is locked/suspended/etc.
        if (!AccountStatusPolicy.isAccessAllowed(user.getStatus())) {
            auditLogService.log(
                AuditLogService.EVT_LOGIN_FAILED, null, user.getId(),
                "blocked_status", null,
                Map.of("status", user.getStatus().name())
            );
            throw IamException.accountBlocked(user.getStatus().name().toLowerCase());
        }

        // Validate password
        if (!passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            auditLogService.log(
                AuditLogService.EVT_LOGIN_FAILED, null, user.getId(),
                "bad_credentials", null, Map.of()
            );
            throw IamException.invalidCredentials();
        }

        // Create session
        String rawRefreshToken = jwtUtil.generateRawRefreshToken();
        UserSession session = UserSession.builder()
            .user(user)
            .refreshTokenHash(jwtUtil.hashRefreshToken(rawRefreshToken))
            .deviceInfo(req.deviceInfo())
            .ipHash(req.ipAddress() != null ? sha256(req.ipAddress()) : null)
            .expiresAt(jwtUtil.refreshTokenExpiry())
            .build();
        sessionRepository.save(session);

        // Audit
        auditLogService.log(
            AuditLogService.EVT_LOGIN_SUCCESS, user.getId(), user.getId(),
            null, null,
            Map.of("sessionId", session.getId().toString())
        );

        List<String> roles = extractRoleCodes(user);
        String accessToken = jwtUtil.generateAccessToken(user.getId(), roles);

        return new AuthResponse(
            user.getId(),
            accessToken,
            rawRefreshToken,
            Instant.now().plusMillis(900_000),
            roles,
            user.getStatus().name()
        );
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Refresh Token
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Rotate refresh token: invalidate old session, create new one.
     * ADR-001: refresh token rotation on each use.
     *
     * @throws IamException IAM-007 on invalid/expired refresh token
     */
    @Transactional
    public AuthResponse refresh(String rawRefreshToken, String deviceInfo) {
        String tokenHash = jwtUtil.hashRefreshToken(rawRefreshToken);

        UserSession oldSession = sessionRepository
            .findByRefreshTokenHashAndRevokedAtIsNullAndExpiresAtAfter(
                tokenHash, Instant.now())
            .orElseThrow(IamException::invalidRefreshToken);

        User user = oldSession.getUser();

        if (!AccountStatusPolicy.isAccessAllowed(user.getStatus())) {
            throw IamException.accountBlocked(user.getStatus().name().toLowerCase());
        }

        // Revoke old session (rotation)
        oldSession.setRevokedAt(Instant.now());
        oldSession.setRevokedReason("token_rotated");
        sessionRepository.save(oldSession);

        // Create new session
        String newRawToken = jwtUtil.generateRawRefreshToken();
        UserSession newSession = UserSession.builder()
            .user(user)
            .refreshTokenHash(jwtUtil.hashRefreshToken(newRawToken))
            .deviceInfo(deviceInfo)
            .expiresAt(jwtUtil.refreshTokenExpiry())
            .build();
        sessionRepository.save(newSession);

        auditLogService.log(
            AuditLogService.EVT_TOKEN_REFRESHED, user.getId(), user.getId(),
            null, null,
            Map.of("newSessionId", newSession.getId().toString())
        );

        List<String> roles = extractRoleCodes(user);
        return new AuthResponse(
            user.getId(),
            jwtUtil.generateAccessToken(user.getId(), roles),
            newRawToken,
            Instant.now().plusMillis(900_000),
            roles,
            user.getStatus().name()
        );
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Logout
    // ─────────────────────────────────────────────────────────────────────────

    /** Revoke the specific session identified by sessionId. */
    @Transactional
    public void logout(UUID sessionId, UUID userId) {
        sessionRepository.findById(sessionId).ifPresent(session -> {
            if (session.getUser().getId().equals(userId)) {
                session.setRevokedAt(Instant.now());
                session.setRevokedReason("user_logout");
                sessionRepository.save(session);
            }
        });
        auditLogService.log(
            AuditLogService.EVT_LOGOUT, userId, userId,
            "user_logout", null, Map.of("sessionId", sessionId.toString())
        );
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Private helpers
    // ─────────────────────────────────────────────────────────────────────────

    private User findByLoginIdentifier(String identifier) {
        if (!StringUtils.hasText(identifier)) {
            throw IamException.invalidCredentials();
        }
        // Try email hash first
        String emailHash = sha256(normalizeEmail(identifier));
        Optional<User> byEmail = userRepository.findByEmailHash(emailHash);
        if (byEmail.isPresent()) return byEmail.get();

        // Try phone hash
        String phoneHash = sha256(normalizePhone(identifier));
        return userRepository.findByPhoneHash(phoneHash)
            .orElseThrow(IamException::invalidCredentials);
    }

    private Role resolveRole(String requestedRole, String invitationToken) {
        // PARENT is openly registerable; all other roles require invitation
        boolean isOpenRole = "PARENT".equalsIgnoreCase(requestedRole);
        if (!isOpenRole && !StringUtils.hasText(invitationToken)) {
            throw IamException.invalidInvitationToken();
        }
        return roleRepository.findByCode(requestedRole.toUpperCase())
            .orElseThrow(() -> new IamException("IAM-VAL",
                "Unknown role: " + requestedRole,
                org.springframework.http.HttpStatus.BAD_REQUEST));
    }

    private User buildUser(RegisterRequest req, Role role, boolean isOAuth) {
        User.UserBuilder builder = User.builder()
            .displayName(req.displayName())
            .status(AccountStatus.PENDING_VERIFICATION)
            .authProvider(isOAuth
                ? AuthProvider.valueOf(req.oauthProvider().toUpperCase())
                : AuthProvider.LOCAL);

        if (!isOAuth) {
            if (StringUtils.hasText(req.email())) {
                builder.emailHash(sha256(normalizeEmail(req.email())));
                builder.emailEncrypted(aesEncryptionService.encrypt(req.email()));
            }
            if (StringUtils.hasText(req.phone())) {
                builder.phoneHash(sha256(normalizePhone(req.phone())));
                builder.phoneEncrypted(aesEncryptionService.encrypt(req.phone()));
            }
            builder.passwordHash(passwordEncoder.encode(req.password()));
        }

        return builder.build();
    }

    private AuthResponse buildAuthResponse(User user, Role role) {
        List<String> roles = List.of(role.getCode());
        return new AuthResponse(
            user.getId(),
            jwtUtil.generateAccessToken(user.getId(), roles),
            null, // No refresh token on registration — user must login
            Instant.now().plusMillis(900_000),
            roles,
            user.getStatus().name()
        );
    }

    private List<String> extractRoleCodes(User user) {
        return user.getRoles().stream()
            .map(ur -> ur.getRole().getCode())
            .toList();
    }

    /** SHA-256 hex digest for hashing PII identifiers. */
    public static String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    public static String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase();
    }

    public static String normalizePhone(String phone) {
        return phone == null ? "" : phone.trim().replaceAll("\\s+", "");
    }
}
