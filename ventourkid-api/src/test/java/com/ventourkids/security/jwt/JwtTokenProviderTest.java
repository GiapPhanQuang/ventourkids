package com.ventourkids.security.jwt;

import com.ventourkids.features.identity.entity.Account;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtTokenProviderTest {
    private static final String ACCESS_SECRET = "test-access-secret-that-is-at-least-32-bytes-long";
    private static final String OTHER_SECRET = "other-test-secret-that-is-at-least-32-bytes-long";

    @Test
    void generatesRequiredIdentityAndAuthorizationClaims() {
        JwtTokenProvider provider = provider(ACCESS_SECRET, 3_600);
        Account account = account();

        String token = provider.generateAccessToken(
                account,
                List.of("PARENT"),
                List.of("PROFILE_READ", "PROFILE_UPDATE"));
        Claims claims = provider.parse(token);

        assertEquals(account.getId().toString(), claims.getSubject());
        assertNotNull(claims.getId());
        assertFalse(claims.getId().isBlank());
        assertEquals(List.of("PARENT"), claims.get("roles", List.class));
        assertEquals(List.of("PROFILE_READ", "PROFILE_UPDATE"), claims.get("permissions", List.class));
        assertNotNull(claims.getIssuedAt());
        assertNotNull(claims.getExpiration());
        long lifetimeSeconds = claims.getExpiration().toInstant().getEpochSecond()
                - claims.getIssuedAt().toInstant().getEpochSecond();
        assertEquals(3_600, lifetimeSeconds);
    }

    @Test
    void rejectsTokenSignedWithDifferentSecret() {
        String token = provider(ACCESS_SECRET, 3_600)
                .generateAccessToken(account(), List.of("PARENT"), List.of("PROFILE_READ"));

        assertThrows(RuntimeException.class, () -> provider(OTHER_SECRET, 3_600).parse(token));
    }

    @Test
    void rejectsExpiredToken() {
        String token = provider(ACCESS_SECRET, -1)
                .generateAccessToken(account(), List.of("PARENT"), List.of("PROFILE_READ"));

        assertThrows(RuntimeException.class, () -> provider(ACCESS_SECRET, 3_600).parse(token));
    }

    @Test
    void extractJtiReturnsEmptyForMalformedToken() {
        assertTrue(provider(ACCESS_SECRET, 3_600).extractJti("not-a-jwt").isEmpty());
    }

    private JwtTokenProvider provider(String secret, long accessTtlSeconds) {
        return new JwtTokenProvider(new JwtProperties(secret, OTHER_SECRET, accessTtlSeconds, 604_800));
    }

    private Account account() {
        Account account = new Account();
        account.setId(UUID.randomUUID());
        account.setPhoneNumber("+84901234567");
        account.setFullName("Synthetic Parent");
        return account;
    }
}
