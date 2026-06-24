package com.ventourkids.security.jwt;

import com.ventourkids.features.identity.entity.Account;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Provides methods for generating and parsing JWT tokens.
 */
@Component
public class JwtTokenProvider {
    private final JwtProperties properties;
    private final SecretKey accessKey;

    /**
     * Constructs a new JwtTokenProvider with the specified JWT properties.
     *
     * @param properties the JWT properties containing secrets and TTL values
     */
    public JwtTokenProvider(JwtProperties properties) {
        this.properties = properties;
        this.accessKey = Keys.hmacShaKeyFor(properties.accessSecret().getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Generates a JWT access token for the specified account.
     *
     * @param account     the account for which to generate the access token
     * @param roles       the role codes assigned to the account
     * @param permissions the effective permission codes to embed in the token
     * @return the generated JWT access token
     */
    public String generateAccessToken(Account account, List<String> roles, List<String> permissions) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(properties.accessTtlSeconds());
        return Jwts.builder()
                .subject(account.getId().toString())
                .id(UUID.randomUUID().toString())
                .claim("phoneNumber", account.getPhoneNumber())
                .claim("roles", List.copyOf(roles))
                .claim("permissions", List.copyOf(permissions))
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(accessKey)
                .compact();
    }

    /**
     * Parses the specified JWT token and returns its claims.
     *
     * @param token the JWT token to parse
     * @return the claims contained in the JWT token
     */
    public Claims parse(String token) {
        return Jwts.parser()
                .verifyWith(accessKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    /**
     * Extracts the JTI (JWT ID) from the specified JWT token.
     *
     * @param token the JWT token from which to extract the JTI
     * @return an Optional containing the JTI if present, or an empty Optional if
     *         parsing fails
     */
    public Optional<String> extractJti(String token) {
        try {
            return Optional.ofNullable(parse(token).getId());
        } catch (RuntimeException exception) {
            return Optional.empty();
        }
    }

    /**
     * Returns the time-to-live (TTL) in seconds for access tokens.
     *
     * @return the TTL in seconds for access tokens
     */
    public long getAccessTtlSeconds() {
        return properties.accessTtlSeconds();
    }

    /**
     * Returns the time-to-live (TTL) in seconds for refresh tokens.
     *
     * @return the TTL in seconds for refresh tokens
     */
    public long getRefreshTtlSeconds() {
        return properties.refreshTtlSeconds();
    }
}
