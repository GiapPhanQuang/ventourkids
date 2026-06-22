package com.ventourkids.features.identity.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.common.util.HashUtils;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.security.jwt.JwtTokenProvider;
import org.springframework.http.HttpStatus;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Service for managing refresh tokens and sessions.
 */
@Service
public class RefreshTokenService {
    private static final String TOKEN_PREFIX = "auth:refresh:token:";
    private static final String ACCOUNT_PREFIX = "auth:refresh:account:";
    private static final String FIELD_STATUS = "status";
    private static final String FIELD_ACCOUNT_ID = "accountId";
    private static final String FIELD_DEVICE_ID = "deviceId";
    private static final String FIELD_IP_ADDRESS = "ipAddress";
    private static final String FIELD_USER_AGENT = "userAgent";
    private static final String FIELD_CREATED_AT = "createdAt";
    private static final String FIELD_EXPIRES_AT = "expiresAt";
    private static final String FIELD_ROTATED_FROM = "rotatedFrom";
    private static final String FIELD_REVOKED_AT = "revokedAt";
    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final String STATUS_REVOKED = "REVOKED";

    private final StringRedisTemplate redisTemplate;
    private final AccountRepository accountRepository;
    private final JwtTokenProvider jwtTokenProvider;
    private final SecureRandom secureRandom = new SecureRandom();

    /**
     * Constructs a new RefreshTokenService with the specified dependencies.
     *
     * @param refreshSessionRepository the repository for managing refresh sessions
     * @param jwtTokenProvider         the JWT token provider for generating and
     *                                 validating tokens
     */
    public RefreshTokenService(
            StringRedisTemplate redisTemplate,
            AccountRepository accountRepository,
            JwtTokenProvider jwtTokenProvider
    ) {
        this.redisTemplate = redisTemplate;
        this.accountRepository = accountRepository;
        this.jwtTokenProvider = jwtTokenProvider;
    }

    /**
     * Creates a new refresh session for the specified account and device.
     *
     * @param account   the account for which to create the refresh session
     * @param deviceId  the device ID associated with the session
     * @param ipAddress the IP address of the client
     * @param userAgent the user agent of the client
     * @return the generated refresh token
     */
    @Transactional
    public String create(Account account, String deviceId, String ipAddress, String userAgent) {
        String token = generateOpaqueToken();
        saveActiveSession(token, account, deviceId, ipAddress, userAgent, null);
        return token;
    }

    /**
     * Rotates the refresh token by revoking the old session and creating a new one.
     *
     * @param refreshToken the current refresh token to be rotated
     * @return a RotatedRefreshToken containing the account and new refresh token
     * @throws AppException if the refresh token is invalid, expired, or reused
     */
    @Transactional
    public RotatedRefreshToken rotate(String refreshToken) {
        if (!StringUtils.hasText(refreshToken)) {
            throw invalidRefreshToken();
        }
        String oldTokenHash = HashUtils.sha256(refreshToken);
        String oldTokenKey = tokenKey(oldTokenHash);
        Map<String, String> oldSession = hashOps().entries(oldTokenKey);
        if (oldSession.isEmpty()) {
            throw invalidRefreshToken();
        }

        String accountId = oldSession.get(FIELD_ACCOUNT_ID);
        if (!STATUS_ACTIVE.equals(oldSession.get(FIELD_STATUS))) {
            revokeAllByAccountId(accountId);
            throw new AppException(
                    "AUTH_REFRESH_REUSE_DETECTED",
                    "Refresh token reuse detected",
                    HttpStatus.UNAUTHORIZED);
        }

        Account account = requireAccount(accountId);
        markRevokedUntilCurrentExpiry(oldTokenKey);
        String newToken = generateOpaqueToken();
        saveActiveSession(
                newToken,
                account,
                oldSession.get(FIELD_DEVICE_ID),
                oldSession.get(FIELD_IP_ADDRESS),
                oldSession.get(FIELD_USER_AGENT),
                oldTokenHash
        );
        return new RotatedRefreshToken(account, newToken);
    }

    @Transactional
    public void revoke(String refreshToken) {
        if (!StringUtils.hasText(refreshToken)) {
            return;
        }
        String tokenHash = HashUtils.sha256(refreshToken);
        String tokenKey = tokenKey(tokenHash);
        String accountId = hashOps().get(tokenKey, FIELD_ACCOUNT_ID);
        redisTemplate.delete(tokenKey);
        if (StringUtils.hasText(accountId)) {
            setOps().remove(accountKey(accountId), tokenHash);
        }
    }

    @Transactional
    public void revokeAll(Account account) {
        if (account == null || account.getId() == null) {
            return;
        }
        revokeAllByAccountId(account.getId().toString());
    }

    private void saveActiveSession(
            String token,
            Account account,
            String deviceId,
            String ipAddress,
            String userAgent,
            String rotatedFromTokenHash
    ) {
        Instant now = Instant.now();
        long ttlSeconds = jwtTokenProvider.getRefreshTtlSeconds();
        String tokenHash = HashUtils.sha256(token);
        String tokenKey = tokenKey(tokenHash);
        String accountKey = accountKey(account.getId().toString());

        Map<String, String> values = new LinkedHashMap<>();
        values.put(FIELD_STATUS, STATUS_ACTIVE);
        values.put(FIELD_ACCOUNT_ID, account.getId().toString());
        putIfPresent(values, FIELD_DEVICE_ID, deviceId);
        putIfPresent(values, FIELD_IP_ADDRESS, ipAddress);
        putIfPresent(values, FIELD_USER_AGENT, userAgent);
        putIfPresent(values, FIELD_ROTATED_FROM, rotatedFromTokenHash);
        values.put(FIELD_CREATED_AT, now.toString());
        values.put(FIELD_EXPIRES_AT, now.plusSeconds(ttlSeconds).toString());

        hashOps().putAll(tokenKey, values);
        redisTemplate.expire(tokenKey, Duration.ofSeconds(ttlSeconds));
        setOps().add(accountKey, tokenHash);
        redisTemplate.expire(accountKey, Duration.ofSeconds(ttlSeconds));
    }

    private void markRevokedUntilCurrentExpiry(String tokenKey) {
        Long remainingSeconds = redisTemplate.getExpire(tokenKey, TimeUnit.SECONDS);
        long replayDetectionTtl = remainingSeconds != null && remainingSeconds > 0
                ? remainingSeconds
                : jwtTokenProvider.getRefreshTtlSeconds();
        hashOps().put(tokenKey, FIELD_STATUS, STATUS_REVOKED);
        hashOps().put(tokenKey, FIELD_REVOKED_AT, Instant.now().toString());
        redisTemplate.expire(tokenKey, Duration.ofSeconds(replayDetectionTtl));
    }

    private void revokeAllByAccountId(String accountId) {
        if (!StringUtils.hasText(accountId)) {
            return;
        }
        String accountKey = accountKey(accountId);
        Set<String> tokenHashes = setOps().members(accountKey);
        if (tokenHashes != null && !tokenHashes.isEmpty()) {
            redisTemplate.delete(tokenHashes.stream().map(this::tokenKey).toList());
        }
        redisTemplate.delete(accountKey);
    }

    private Account requireAccount(String accountId) {
        try {
            return accountRepository.findById(UUID.fromString(accountId))
                    .orElseThrow(this::invalidRefreshToken);
        } catch (IllegalArgumentException exception) {
            throw invalidRefreshToken();
        }
    }

    private AppException invalidRefreshToken() {
        return new AppException(
                "AUTH_REFRESH_INVALID",
                "Refresh token invalid or expired",
                HttpStatus.UNAUTHORIZED
        );
    }

    private HashOperations<String, String, String> hashOps() {
        return redisTemplate.opsForHash();
    }

    private SetOperations<String, String> setOps() {
        return redisTemplate.opsForSet();
    }

    private String tokenKey(String tokenHash) {
        return TOKEN_PREFIX + tokenHash;
    }

    private String accountKey(String accountId) {
        return ACCOUNT_PREFIX + accountId;
    }

    private void putIfPresent(Map<String, String> values, String key, String value) {
        if (StringUtils.hasText(value)) {
            values.put(key, value);
        }
    }

    private String generateOpaqueToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * A record representing a rotated refresh token.
     *
     * @param account      the account associated with the rotated token
     * @param refreshToken the new refresh token
     */
    public record RotatedRefreshToken(Account account, String refreshToken) {
    }
}
