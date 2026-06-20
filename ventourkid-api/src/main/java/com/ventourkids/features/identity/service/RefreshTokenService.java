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

/**
 * Service for managing refresh tokens and sessions.
 */
@Service
public class RefreshTokenService {
    private final RefreshSessionRepository refreshSessionRepository;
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
            RefreshSessionRepository refreshSessionRepository,
            JwtTokenProvider jwtTokenProvider) {
        this.refreshSessionRepository = refreshSessionRepository;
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

    /**
     * Rotates the refresh token by revoking the old session and creating a new one.
     *
     * @param refreshToken the current refresh token to be rotated
     * @return a RotatedRefreshToken containing the account and new refresh token
     * @throws AppException if the refresh token is invalid, expired, or reused
     */
    @Transactional
    public RotatedRefreshToken rotate(String refreshToken) {
        RefreshSession oldSession = refreshSessionRepository.findByRefreshTokenHash(HashUtils.sha256(refreshToken))
                .orElseThrow(() -> new AppException(
                        "AUTH_REFRESH_INVALID",
                        "Refresh token invalid or expired",
                        HttpStatus.UNAUTHORIZED));

        if (!oldSession.isActive()) {
            refreshSessionRepository.deleteByAccount(oldSession.getAccount());
            throw new AppException(
                    "AUTH_REFRESH_REUSE_DETECTED",
                    "Refresh token reuse detected",
                    HttpStatus.UNAUTHORIZED);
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

    /**
     * Revokes the refresh session associated with the specified refresh token.
     *
     * @param refreshToken the refresh token to revoke
     */
    @Transactional
    public void revoke(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank())
            return;
        refreshSessionRepository.findByRefreshTokenHash(HashUtils.sha256(refreshToken))
                .ifPresent(session -> session.setRevokedAt(Instant.now()));
    }

    /**
     * Generates a secure opaque token for use as a refresh token.
     *
     * @return the generated opaque token
     */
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
