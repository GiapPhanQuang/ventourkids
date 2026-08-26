package com.ventourkids.features.identity.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.common.util.HashUtils;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.security.jwt.JwtTokenProvider;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/** Manages opaque, single-use refresh tokens in Redis. */
@Service
public class RefreshTokenService {
    private static final String TOKEN_PREFIX = "auth:refresh:token:";
    private static final String ACCOUNT_PREFIX = "auth:refresh:account:";
    private static final String INDEX_KEY = "auth:refresh:index";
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

    public RefreshTokenService(
            StringRedisTemplate redisTemplate,
            AccountRepository accountRepository,
            JwtTokenProvider jwtTokenProvider) {
        this.redisTemplate = redisTemplate;
        this.accountRepository = accountRepository;
        this.jwtTokenProvider = jwtTokenProvider;
    }

    @Transactional
    public String create(Account account, String deviceId, String ipAddress, String userAgent) {
        String token = generateOpaqueToken();
        saveActiveSession(token, account, deviceId, ipAddress, userAgent, null);
        return token;
    }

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
                oldTokenHash);
        return new RotatedRefreshToken(account, newToken);
    }

    @Transactional
    public void revoke(String refreshToken) {
        if (!StringUtils.hasText(refreshToken)) {
            return;
        }
        String tokenHash = HashUtils.sha256(refreshToken);
        removeSession(tokenHash);
    }

    public Optional<RefreshSessionView> findByTokenHash(String tokenHash) {
        if (!StringUtils.hasText(tokenHash)) {
            return Optional.empty();
        }
        Map<String, String> values = hashOps().entries(tokenKey(tokenHash.trim()));
        if (values == null || values.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(toView(tokenHash.trim(), values));
    }

    public List<RefreshSessionView> listSessions() {
        Set<String> tokenHashes = setOps().members(INDEX_KEY);
        if (tokenHashes == null || tokenHashes.isEmpty()) {
            tokenHashes = scanExistingTokenHashes();
            if (!tokenHashes.isEmpty()) {
                setOps().add(INDEX_KEY, tokenHashes.toArray(String[]::new));
            }
        }
        List<RefreshSessionView> sessions = new ArrayList<>();
        List<String> staleHashes = new ArrayList<>();
        for (String tokenHash : tokenHashes) {
            if (!StringUtils.hasText(tokenHash)) {
                continue;
            }
            Map<String, String> values = hashOps().entries(tokenKey(tokenHash));
            if (values == null || values.isEmpty()) {
                staleHashes.add(tokenHash);
                continue;
            }
            sessions.add(toView(tokenHash, values));
        }
        if (!staleHashes.isEmpty()) {
            setOps().remove(INDEX_KEY, staleHashes.toArray(String[]::new));
        }
        sessions.sort((left, right) -> {
            Instant rightCreated = right.createdAt() == null ? Instant.EPOCH : right.createdAt();
            Instant leftCreated = left.createdAt() == null ? Instant.EPOCH : left.createdAt();
            return rightCreated.compareTo(leftCreated);
        });
        return sessions;
    }

    public long countActive() {
        return listSessions().stream().filter(RefreshSessionView::active).count();
    }

    public RefreshSessionView revokeByTokenHash(String tokenHash) {
        RefreshSessionView session = findByTokenHash(tokenHash)
                .orElseThrow(() -> new AppException(
                        "ADM_SESSION_NOT_FOUND",
                        "Session not found",
                        HttpStatus.NOT_FOUND));
        removeSession(tokenHash.trim());
        return session;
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
            String rotatedFromTokenHash) {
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
        setOps().add(INDEX_KEY, tokenHash);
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
            setOps().remove(INDEX_KEY, tokenHashes.toArray(String[]::new));
        }
        redisTemplate.delete(accountKey);
    }

    private Set<String> scanExistingTokenHashes() {
        Set<String> hashes = new LinkedHashSet<>();
        ScanOptions options = ScanOptions.scanOptions().match(TOKEN_PREFIX + "*").count(200).build();
        try (Cursor<String> cursor = redisTemplate.scan(options)) {
            while (cursor.hasNext()) {
                String key = cursor.next();
                if (key != null && key.startsWith(TOKEN_PREFIX)) {
                    hashes.add(key.substring(TOKEN_PREFIX.length()));
                }
            }
        }
        return hashes;
    }

    private void removeSession(String tokenHash) {
        String tokenKey = tokenKey(tokenHash);
        String accountId = hashOps().get(tokenKey, FIELD_ACCOUNT_ID);
        redisTemplate.delete(tokenKey);
        if (StringUtils.hasText(accountId)) {
            setOps().remove(accountKey(accountId), tokenHash);
        }
        setOps().remove(INDEX_KEY, tokenHash);
    }

    private RefreshSessionView toView(String tokenHash, Map<String, String> values) {
        Instant expiresAt = parseInstant(values.get(FIELD_EXPIRES_AT));
        Instant revokedAt = parseInstant(values.get(FIELD_REVOKED_AT));
        boolean active = STATUS_ACTIVE.equals(values.get(FIELD_STATUS))
                && revokedAt == null
                && (expiresAt == null || expiresAt.isAfter(Instant.now()));
        UUID accountId = null;
        String accountIdValue = values.get(FIELD_ACCOUNT_ID);
        if (StringUtils.hasText(accountIdValue)) {
            try {
                accountId = UUID.fromString(accountIdValue);
            } catch (IllegalArgumentException ignored) {
                accountId = null;
            }
        }
        return new RefreshSessionView(
                tokenHash,
                accountId,
                values.get(FIELD_DEVICE_ID),
                values.get(FIELD_IP_ADDRESS),
                values.get(FIELD_USER_AGENT),
                active,
                parseInstant(values.get(FIELD_CREATED_AT)),
                expiresAt,
                revokedAt);
    }

    private Instant parseInstant(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return Instant.parse(value);
        } catch (RuntimeException exception) {
            return null;
        }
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
                HttpStatus.UNAUTHORIZED);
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

    public record RotatedRefreshToken(Account account, String refreshToken) {
    }

    public record RefreshSessionView(
            String tokenHash,
            UUID accountId,
            String deviceId,
            String ipAddress,
            String userAgent,
            boolean active,
            Instant createdAt,
            Instant expiresAt,
            Instant revokedAt) {
    }
}
