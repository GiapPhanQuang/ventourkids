package com.ktbms.iam.security;

import com.ktbms.iam.config.JwtProperties;
import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;

/**
 * JWT and refresh token utilities.
 * ADR-001:
 *  - Access token: signed JWT, short-lived (15 min), stateless
 *  - Refresh token: opaque random bytes, stored as SHA-256 hash
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JwtUtil {

    private final JwtProperties props;

    private SecretKey signingKey() {
        byte[] keyBytes = props.secret().getBytes(StandardCharsets.UTF_8);
        // Ensure at least 32 bytes for HMAC-SHA256
        if (keyBytes.length < 32) {
            keyBytes = Arrays.copyOf(keyBytes, 32);
        }
        return Keys.hmacShaKeyFor(keyBytes);
    }

    /**
     * Generate signed JWT access token.
     *
     * @param userId  UUID of authenticated user
     * @param roles   list of role codes granted to the user
     * @return signed compact JWT string
     */
    public String generateAccessToken(UUID userId, List<String> roles) {
        Instant now = Instant.now();
        return Jwts.builder()
            .subject(userId.toString())
            .claim("roles", roles)
            .issuedAt(Date.from(now))
            .expiration(Date.from(now.plusMillis(props.accessTokenExpirationMs())))
            .signWith(signingKey())
            .compact();
    }

    /**
     * Parse and validate JWT; returns Claims.
     *
     * @throws JwtException when token is invalid, expired, or tampered
     */
    public Claims parseAndValidate(String token) {
        return Jwts.parser()
            .verifyWith(signingKey())
            .build()
            .parseSignedClaims(token)
            .getPayload();
    }

    /** Extract userId (subject) from a validated JWT. */
    public UUID extractUserId(Claims claims) {
        return UUID.fromString(claims.getSubject());
    }

    /** Extract roles list from a validated JWT. */
    @SuppressWarnings("unchecked")
    public List<String> extractRoles(Claims claims) {
        Object roles = claims.get("roles");
        if (roles instanceof List<?> list) {
            return (List<String>) list;
        }
        return List.of();
    }

    // ─── Refresh token helpers ──────────────────────────────────────────────

    /** Generate a cryptographically secure opaque refresh token (raw, 64 bytes). */
    public String generateRawRefreshToken() {
        byte[] bytes = new byte[64];
        new SecureRandom().nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * Hash a raw refresh token for safe storage.
     * ADR-001: SHA-256(token + pepper) — plaintext must never be persisted.
     */
    public String hashRefreshToken(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            String salted = rawToken + props.refreshTokenPepper();
            byte[] hash = digest.digest(salted.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to hash refresh token", e);
        }
    }

    /** Calculate refresh token expiry instant. */
    public Instant refreshTokenExpiry() {
        return Instant.now().plusMillis(props.refreshTokenExpirationMs());
    }
}
