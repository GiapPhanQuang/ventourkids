package com.ventourkids.security.jwt;

import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.security.permission.RolePermissionService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;

@Component
public class JwtTokenProvider {
    private final JwtProperties properties;
    private final RolePermissionService rolePermissionService;
    private final SecretKey accessKey;

    public JwtTokenProvider(JwtProperties properties, RolePermissionService rolePermissionService) {
        this.properties = properties;
        this.rolePermissionService = rolePermissionService;
        this.accessKey = Keys.hmacShaKeyFor(properties.accessSecret().getBytes(StandardCharsets.UTF_8));
    }

    public String generateAccessToken(Account account) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(properties.accessTtlSeconds());
        return Jwts.builder()
                .subject(account.getId().toString())
                .id(UUID.randomUUID().toString())
                .claim("phoneNumber", account.getPhoneNumber())
                .claim("roles", account.getRole().name())
                .claim("permissions", rolePermissionService.permissionCodesFor(account.getRole()))
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(accessKey)
                .compact();
    }

    public Claims parse(String token) {
        return Jwts.parser()
                .verifyWith(accessKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public Optional<String> extractJti(String token) {
        try {
            return Optional.ofNullable(parse(token).getId());
        } catch (RuntimeException exception) {
            return Optional.empty();
        }
    }

    public long getAccessTtlSeconds() {
        return properties.accessTtlSeconds();
    }

    public long getRefreshTtlSeconds() {
        return properties.refreshTtlSeconds();
    }
}
