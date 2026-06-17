package com.ventourkids.features.identity.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.common.util.HashUtils;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.RefreshSession;
import com.ventourkids.features.identity.repository.RefreshSessionRepository;
import com.ventourkids.security.jwt.JwtTokenProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;

@Service
public class RefreshTokenService {
    private final RefreshSessionRepository refreshSessionRepository;
    private final JwtTokenProvider jwtTokenProvider;
    private final SecureRandom secureRandom = new SecureRandom();

    public RefreshTokenService(
            RefreshSessionRepository refreshSessionRepository,
            JwtTokenProvider jwtTokenProvider
    ) {
        this.refreshSessionRepository = refreshSessionRepository;
        this.jwtTokenProvider = jwtTokenProvider;
    }

    @Transactional
    public String create(Account account, String deviceId, String ipAddress, String userAgent) {
        String token = generateOpaqueToken();
        RefreshSession session = new RefreshSession();
        session.setAccount(account);
        session.setRefreshTokenHash(HashUtils.sha256(token));
        session.setDeviceId(deviceId);
        session.setIpAddress(ipAddress);
        session.setUserAgent(userAgent);
        session.setExpiresAt(Instant.now().plusSeconds(jwtTokenProvider.getRefreshTtlSeconds()));
        refreshSessionRepository.save(session);
        return token;
    }

    @Transactional
    public RotatedRefreshToken rotate(String refreshToken) {
        RefreshSession oldSession = refreshSessionRepository.findByRefreshTokenHash(HashUtils.sha256(refreshToken))
                .orElseThrow(() -> new AppException(
                        "AUTH_REFRESH_INVALID",
                        "Refresh token invalid or expired",
                        HttpStatus.UNAUTHORIZED
                ));

        if (!oldSession.isActive()) {
            refreshSessionRepository.deleteByAccount(oldSession.getAccount());
            throw new AppException(
                    "AUTH_REFRESH_REUSE_DETECTED",
                    "Refresh token reuse detected",
                    HttpStatus.UNAUTHORIZED
            );
        }

        oldSession.setRevokedAt(Instant.now());
        String newToken = generateOpaqueToken();
        RefreshSession newSession = new RefreshSession();
        newSession.setAccount(oldSession.getAccount());
        newSession.setRefreshTokenHash(HashUtils.sha256(newToken));
        newSession.setDeviceId(oldSession.getDeviceId());
        newSession.setIpAddress(oldSession.getIpAddress());
        newSession.setUserAgent(oldSession.getUserAgent());
        newSession.setRotatedFromSessionId(oldSession.getId());
        newSession.setExpiresAt(Instant.now().plusSeconds(jwtTokenProvider.getRefreshTtlSeconds()));
        refreshSessionRepository.save(newSession);
        return new RotatedRefreshToken(oldSession.getAccount(), newToken);
    }

    private String generateOpaqueToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public record RotatedRefreshToken(Account account, String refreshToken) {
    }
}
