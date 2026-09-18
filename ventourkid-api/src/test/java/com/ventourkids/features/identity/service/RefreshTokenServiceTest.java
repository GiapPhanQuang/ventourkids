package com.ventourkids.features.identity.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.common.util.HashUtils;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.AccountStatus;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.security.jwt.JwtTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class RefreshTokenServiceTest {
    private static final String TOKEN_PREFIX = "auth:refresh:token:";
    private static final String ACCOUNT_PREFIX = "auth:refresh:account:";

    private StringRedisTemplate redisTemplate;
    private HashOperations<String, String, String> hashOps;
    private SetOperations<String, String> setOps;
    private AccountRepository accountRepository;
    private JwtTokenProvider jwtTokenProvider;
    private RefreshTokenService refreshTokenService;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        hashOps = mock(HashOperations.class);
        setOps = mock(SetOperations.class);
        accountRepository = mock(AccountRepository.class);
        jwtTokenProvider = mock(JwtTokenProvider.class);

        when(redisTemplate.<String, String>opsForHash()).thenReturn(hashOps);
        when(redisTemplate.opsForSet()).thenReturn(setOps);
        when(jwtTokenProvider.getRefreshTtlSeconds()).thenReturn(3_600L);

        refreshTokenService = new RefreshTokenService(redisTemplate, accountRepository, jwtTokenProvider);
    }

    @Test
    void createStoresRefreshSessionInRedisWithAccountIndex() {
        Account account = activeAccount();

        String refreshToken = refreshTokenService.create(account, "web", "127.0.0.1", "JUnit");

        assertFalse(refreshToken.isBlank());
        verify(hashOps).putAll(
                argThat(key -> key.startsWith(TOKEN_PREFIX)),
                argThat(values -> values.get("status").equals("ACTIVE")
                        && values.get("accountId").equals(account.getId().toString())
                        && values.get("deviceId").equals("web")
                        && values.get("ipAddress").equals("127.0.0.1")
                        && values.get("userAgent").equals("JUnit"))
        );
        verify(redisTemplate).expire(argThat(key -> key.startsWith(TOKEN_PREFIX)), eq(Duration.ofSeconds(3_600)));
        verify(setOps).add(eq(ACCOUNT_PREFIX + account.getId()), anyString());
        verify(setOps).add(eq("auth:refresh:index"), anyString());
        verify(redisTemplate).expire(eq(ACCOUNT_PREFIX + account.getId()), eq(Duration.ofSeconds(3_600)));
    }

    @Test
    void rotateChecksRedisMarksOldTokenRevokedAndStoresNewToken() {
        Account account = activeAccount();
        String oldRefreshToken = "old-refresh-token";
        String oldTokenHash = HashUtils.sha256(oldRefreshToken);
        String oldTokenKey = TOKEN_PREFIX + oldTokenHash;

        when(hashOps.entries(oldTokenKey)).thenReturn(activeSession(account));
        when(redisTemplate.getExpire(oldTokenKey, TimeUnit.SECONDS)).thenReturn(1_800L);
        when(accountRepository.findById(account.getId())).thenReturn(Optional.of(account));

        RefreshTokenService.RotatedRefreshToken rotated = refreshTokenService.rotate(oldRefreshToken);

        assertEquals(account, rotated.account());
        assertNotEquals(oldRefreshToken, rotated.refreshToken());
        verify(hashOps).put(oldTokenKey, "status", "REVOKED");
        verify(hashOps).put(eq(oldTokenKey), eq("revokedAt"), anyString());
        verify(redisTemplate).expire(oldTokenKey, Duration.ofSeconds(1_800));
        verify(hashOps).putAll(
                argThat(key -> key.startsWith(TOKEN_PREFIX) && !key.equals(oldTokenKey)),
                argThat(values -> values.get("status").equals("ACTIVE")
                        && values.get("accountId").equals(account.getId().toString())
                        && values.get("rotatedFrom").equals(oldTokenHash))
        );
    }

    @Test
    void rotateDetectsReplayAndRevokesAllAccountSessions() {
        Account account = activeAccount();
        String oldRefreshToken = "old-refresh-token";
        String oldTokenHash = HashUtils.sha256(oldRefreshToken);
        String oldTokenKey = TOKEN_PREFIX + oldTokenHash;
        String accountKey = ACCOUNT_PREFIX + account.getId();

        Map<String, String> revokedSession = activeSession(account);
        revokedSession.put("status", "REVOKED");
        when(hashOps.entries(oldTokenKey)).thenReturn(revokedSession);
        when(setOps.members(accountKey)).thenReturn(Set.of(oldTokenHash, "new-token-hash"));

        AppException exception = assertThrows(
                AppException.class,
                () -> refreshTokenService.rotate(oldRefreshToken)
        );

        assertEquals("AUTH_REFRESH_REUSE_DETECTED", exception.getCode());
        verify(redisTemplate).delete(argThat((Collection<String> keys) -> {
            boolean hasOld = false;
            boolean hasNew = false;
            for (String key : keys) {
                hasOld = hasOld || key.equals(TOKEN_PREFIX + oldTokenHash);
                hasNew = hasNew || key.equals(TOKEN_PREFIX + "new-token-hash");
            }
            return hasOld && hasNew;
        }));
        verify(redisTemplate).delete(accountKey);
    }

    @Test
    void rotateRejectsBlankRefreshTokenWithoutTouchingRedis() {
        AppException exception = assertThrows(
                AppException.class,
                () -> refreshTokenService.rotate("  "));

        assertEquals("AUTH_REFRESH_INVALID", exception.getCode());
        verifyNoInteractions(hashOps);
    }

    @Test
    void rotateRejectsMissingRedisSessionAsExpiredRefreshToken() {
        String refreshToken = "expired-refresh-token";
        String tokenKey = TOKEN_PREFIX + HashUtils.sha256(refreshToken);
        when(hashOps.entries(tokenKey)).thenReturn(Map.of());

        AppException exception = assertThrows(
                AppException.class,
                () -> refreshTokenService.rotate(refreshToken));

        assertEquals("AUTH_REFRESH_INVALID", exception.getCode());
        verify(redisTemplate, never()).delete(anyString());
    }

    @Test
    void rotateRejectsSessionWithUnknownAccount() {
        Account account = activeAccount();
        String refreshToken = "refresh-token";
        String tokenKey = TOKEN_PREFIX + HashUtils.sha256(refreshToken);
        when(hashOps.entries(tokenKey)).thenReturn(activeSession(account));
        when(accountRepository.findById(account.getId())).thenReturn(Optional.empty());

        AppException exception = assertThrows(
                AppException.class,
                () -> refreshTokenService.rotate(refreshToken));

        assertEquals("AUTH_REFRESH_INVALID", exception.getCode());
        verify(hashOps, never()).put(eq(tokenKey), eq("status"), eq("REVOKED"));
    }

    @Test
    void revokeBlankRefreshTokenIsNoop() {
        refreshTokenService.revoke(" ");

        verifyNoInteractions(hashOps);
        verify(redisTemplate, never()).delete(anyString());
    }

    @Test
    void revokeDeletesRefreshTokenFromRedisAndAccountIndex() {
        Account account = activeAccount();
        String refreshToken = "refresh-token";
        String tokenHash = HashUtils.sha256(refreshToken);
        String tokenKey = TOKEN_PREFIX + tokenHash;

        when(hashOps.get(tokenKey, "accountId")).thenReturn(account.getId().toString());

        refreshTokenService.revoke(refreshToken);

        verify(redisTemplate).delete(tokenKey);
        verify(setOps).remove(ACCOUNT_PREFIX + account.getId(), tokenHash);
        verify(setOps).remove("auth:refresh:index", tokenHash);
    }

    @Test
    void listSessionsReadsIndexAndSkipsExpiredKeys() {
        Account account = activeAccount();
        String liveHash = "live-hash";
        String staleHash = "stale-hash";
        when(setOps.members("auth:refresh:index")).thenReturn(Set.of(liveHash, staleHash));
        when(hashOps.entries(TOKEN_PREFIX + liveHash)).thenReturn(activeSession(account));
        when(hashOps.entries(TOKEN_PREFIX + staleHash)).thenReturn(Map.of());

        var sessions = refreshTokenService.listSessions();

        assertEquals(1, sessions.size());
        assertEquals(liveHash, sessions.get(0).tokenHash());
        assertEquals(account.getId(), sessions.get(0).accountId());
        verify(setOps).remove(eq("auth:refresh:index"), eq(staleHash));
    }

    @Test
    void revokeByTokenHashRemovesIndexedSession() {
        Account account = activeAccount();
        String tokenHash = "admin-session-hash";
        String tokenKey = TOKEN_PREFIX + tokenHash;
        when(hashOps.entries(tokenKey)).thenReturn(activeSession(account));
        when(hashOps.get(tokenKey, "accountId")).thenReturn(account.getId().toString());

        var revoked = refreshTokenService.revokeByTokenHash(tokenHash);

        assertEquals(account.getId(), revoked.accountId());
        verify(redisTemplate).delete(tokenKey);
        verify(setOps).remove(ACCOUNT_PREFIX + account.getId(), tokenHash);
        verify(setOps).remove("auth:refresh:index", tokenHash);
    }

    @Test
    void revokeByTokenHashRejectsUnknownSession() {
        when(hashOps.entries(TOKEN_PREFIX + "missing")).thenReturn(Map.of());

        AppException exception = assertThrows(
                AppException.class,
                () -> refreshTokenService.revokeByTokenHash("missing"));

        assertEquals("ADM_SESSION_NOT_FOUND", exception.getCode());
    }

    private Map<String, String> activeSession(Account account) {
        Map<String, String> session = new HashMap<>();
        session.put("status", "ACTIVE");
        session.put("accountId", account.getId().toString());
        session.put("deviceId", "web");
        session.put("ipAddress", "127.0.0.1");
        session.put("userAgent", "JUnit");
        return session;
    }

    private Account activeAccount() {
        Account account = new Account();
        account.setId(UUID.randomUUID());
        account.setPhoneNumber("+84901234567");
        account.setEmail("parent@example.com");
        account.setFullName("Parent User");
        account.setPasswordHash("hash");
        account.setStatus(AccountStatus.ACTIVE);
        return account;
    }
}
