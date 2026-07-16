package com.ventourkids.features.identity.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.common.util.HashUtils;
import com.ventourkids.features.identity.config.AuthProperties;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Duration;

/**
 * Service for handling OTP (One-Time Password) operations.
 */
@Service
public class OtpService {
    private static final String OTP_PREFIX = "auth:otp:";
    private static final String ATTEMPT_PREFIX = "auth:otp:attempt:";
    private static final String COOLDOWN_PREFIX = "auth:otp:cooldown:";
    private static final String PENDING_PREFIX = "auth:register:pending:";
    private static final String RESET_OTP_PREFIX = "auth:password-reset:otp:";
    private static final String RESET_ATTEMPT_PREFIX = "auth:password-reset:otp:attempt:";
    private static final String RESET_COOLDOWN_PREFIX = "auth:password-reset:otp:cooldown:";
    private static final String RESET_PENDING_PREFIX = "auth:password-reset:pending:";

    private final StringRedisTemplate redisTemplate;
    private final AuthProperties properties;
    private final SecureRandom secureRandom = new SecureRandom();

    /**
     * Constructs an OtpService with the specified Redis template and authentication
     * properties.
     *
     * @param redisTemplate the Redis template for interacting with Redis
     * @param properties    the authentication properties containing OTP
     *                      configuration
     */
    public OtpService(StringRedisTemplate redisTemplate, AuthProperties properties) {
        this.redisTemplate = redisTemplate;
        this.properties = properties;
    }

    /**
     * Creates a new OTP for a normalized email address or phone number.
     *
     * @param identifier the normalized identifier for which to create the OTP
     * @return the generated OTP
     * @throws AppException if the resend cooldown is active
     */
    public String createRegisterOtp(String identifier) {
        return createOtp(identifier, OTP_PREFIX, ATTEMPT_PREFIX, COOLDOWN_PREFIX, PENDING_PREFIX);
    }

    public String createPasswordResetOtp(String identifier) {
        return createOtp(
                identifier,
                RESET_OTP_PREFIX,
                RESET_ATTEMPT_PREFIX,
                RESET_COOLDOWN_PREFIX,
                RESET_PENDING_PREFIX);
    }

    /**
     * Verifies the provided OTP for the normalized registration identifier.
     *
     * @param identifier the normalized identifier associated with the OTP
     * @param otpCode     the OTP code to verify
     * @throws AppException if the OTP is expired, incorrect, or too many attempts
     *                      have been made
     */
    public void verifyRegisterOtp(String identifier, String otpCode) {
        verifyOtp(identifier, otpCode, OTP_PREFIX, ATTEMPT_PREFIX, PENDING_PREFIX);
    }

    public void verifyPasswordResetOtp(String identifier, String otpCode) {
        verifyOtp(identifier, otpCode, RESET_OTP_PREFIX, RESET_ATTEMPT_PREFIX, RESET_PENDING_PREFIX);
    }

    /**
     * Clears the OTP, attempt count, and pending registration status for the given
     * identifier.
     *
     * @param identifier the identifier for which to clear the OTP and related
     *                    data
     */
    public void clearRegisterOtp(String identifier) {
        clearOtp(identifier, OTP_PREFIX, ATTEMPT_PREFIX, PENDING_PREFIX);
    }

    public void clearPasswordResetOtp(String identifier) {
        clearOtp(identifier, RESET_OTP_PREFIX, RESET_ATTEMPT_PREFIX, RESET_PENDING_PREFIX);
    }

    /**
     * Clears pending registration state after an email or SMS delivery failure.
     *
     * @param identifier the identifier for which to clear the pending
     *                    registration status
     */
    public void clearPendingAfterDeliveryFailure(String identifier) {
        clearRegisterOtp(identifier);
    }

    public void clearPasswordResetAfterDeliveryFailure(String identifier) {
        clearPasswordResetOtp(identifier);
    }

    /**
     * Checks if there is a pending registration for the identifier.
     *
     * @param identifier the identifier to check for pending registration
     * @return true if there is a pending registration, false otherwise
     */
    public boolean hasPendingRegistration(String identifier) {
        return hasPending(identifier, PENDING_PREFIX);
    }

    public boolean hasPendingPasswordReset(String identifier) {
        return hasPending(identifier, RESET_PENDING_PREFIX);
    }

    private String createOtp(
            String identifier,
            String otpPrefix,
            String attemptPrefix,
            String cooldownPrefix,
            String pendingPrefix) {
        if (Boolean.TRUE.equals(redisTemplate.hasKey(cooldownPrefix + identifier))) {
            throw new AppException(
                    "AUTH_OTP_RESEND_TOO_SOON",
                    "OTP resend cooldown is active",
                    HttpStatus.TOO_MANY_REQUESTS);
        }

        String otp = generateOtp(properties.otp().length());
        Duration otpTtl = Duration.ofSeconds(properties.otp().ttlSeconds());
        redisTemplate.opsForValue().set(otpPrefix + identifier, hashOtp(identifier, otp), otpTtl);
        redisTemplate.delete(attemptPrefix + identifier);
        redisTemplate.opsForValue().set(pendingPrefix + identifier, "pending", otpTtl);
        redisTemplate.opsForValue().set(
                cooldownPrefix + identifier,
                "locked",
                Duration.ofSeconds(properties.otp().resendCooldownSeconds()));
        return otp;
    }

    private void verifyOtp(
            String identifier,
            String otpCode,
            String otpPrefix,
            String attemptPrefix,
            String pendingPrefix) {
        String storedHash = redisTemplate.opsForValue().get(otpPrefix + identifier);
        if (storedHash == null) {
            throw new AppException("AUTH_OTP_EXPIRED", "OTP expired", HttpStatus.BAD_REQUEST);
        }

        if (!storedHash.equals(hashOtp(identifier, otpCode))) {
            Long attempts = redisTemplate.opsForValue().increment(attemptPrefix + identifier);
            redisTemplate.expire(attemptPrefix + identifier, Duration.ofSeconds(properties.otp().ttlSeconds()));
            if (attempts != null && attempts >= properties.otp().maxAttempts()) {
                clearOtp(identifier, otpPrefix, attemptPrefix, pendingPrefix);
                throw new AppException("AUTH_OTP_LOCKED", "Too many OTP attempts", HttpStatus.TOO_MANY_REQUESTS);
            }
            throw new AppException("AUTH_OTP_INVALID", "OTP is incorrect", HttpStatus.BAD_REQUEST);
        }
    }

    private void clearOtp(String identifier, String otpPrefix, String attemptPrefix, String pendingPrefix) {
        redisTemplate.delete(otpPrefix + identifier);
        redisTemplate.delete(attemptPrefix + identifier);
        redisTemplate.delete(pendingPrefix + identifier);
    }

    private boolean hasPending(String identifier, String pendingPrefix) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(pendingPrefix + identifier));
    }

    /**
     * Generates a random OTP of the specified length.
     *
     * @param length the length of the OTP to generate
     * @return the generated OTP as a string
     */
    private String generateOtp(int length) {
        int bound = (int) Math.pow(10, length);
        int floor = bound / 10;
        return String.valueOf(floor + secureRandom.nextInt(bound - floor));
    }

    /**
     * Hashes the OTP using SHA-256 along with the normalized identifier.
     *
     * @param identifier the normalized identifier associated with the OTP
     * @param otpCode     the OTP code to hash
     * @return the hashed OTP as a string
     */
    private String hashOtp(String identifier, String otpCode) {
        return HashUtils.sha256(identifier + ":" + otpCode);
    }
}
