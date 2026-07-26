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
     * Generates a short-lived challenge JWT for the invitation set-password flow.
     *
     * <p>The token carries:
     * <ul>
     *   <li>{@code typ = INVITE_SET_PASSWORD}</li>
     *   <li>{@code sub} = accountId</li>
     *   <li>{@code invId} = invitationId (UUID string)</li>
     * </ul>
     * It is signed with the same access key and expires after {@code ttlSeconds}.</p>
     *
     * @param accountId    the account being activated
     * @param invitationId the PENDING invitation record
     * @param ttlSeconds   challenge token TTL (typically 900 s / 15 min)
     * @return compact JWT string
     */
    public String generateChallengeToken(UUID accountId, UUID invitationId, long ttlSeconds) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(ttlSeconds);
        return Jwts.builder()
                .subject(accountId.toString())
                .id(UUID.randomUUID().toString())
                .claim("typ", "INVITE_SET_PASSWORD")
                .claim("invId", invitationId.toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(accessKey)
                .compact();
    }

    /**
     * Parses and validates a challenge JWT, returning its claims.
     *
     * @param token the compact challenge JWT
     * @return the verified claims
     * @throws io.jsonwebtoken.JwtException if the token is invalid, expired, or has wrong typ
     */
    public Claims parseChallengeToken(String token) {
        Claims claims = parse(token);
        if (!"INVITE_SET_PASSWORD".equals(claims.get("typ"))) {
            throw new io.jsonwebtoken.MalformedJwtException("Token is not an invitation challenge");
        }
        return claims;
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
