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
     * Creates a new OTP for the given phone number and stores it in Redis.
     *
     * @param phoneNumber the phone number for which to create the OTP
     * @return the generated OTP
     * @throws AppException if the resend cooldown is active
     */
    public String createRegisterOtp(String phoneNumber) {
        if (Boolean.TRUE.equals(redisTemplate.hasKey(COOLDOWN_PREFIX + phoneNumber))) {
            throw new AppException(
                    "AUTH_OTP_RESEND_TOO_SOON",
                    "OTP resend cooldown is active",
                    HttpStatus.TOO_MANY_REQUESTS);
        }

        String otp = generateOtp(properties.otp().length());
        Duration otpTtl = Duration.ofSeconds(properties.otp().ttlSeconds());
        redisTemplate.opsForValue().set(OTP_PREFIX + phoneNumber, hashOtp(phoneNumber, otp), otpTtl);
        redisTemplate.delete(ATTEMPT_PREFIX + phoneNumber);
        redisTemplate.opsForValue().set(PENDING_PREFIX + phoneNumber, "pending", otpTtl);
        redisTemplate.opsForValue().set(
                COOLDOWN_PREFIX + phoneNumber,
                "locked",
                Duration.ofSeconds(properties.otp().resendCooldownSeconds()));
        return otp;
    }

    /**
     * Verifies the provided OTP for the given phone number.
     *
     * @param phoneNumber the phone number associated with the OTP
     * @param otpCode     the OTP code to verify
     * @throws AppException if the OTP is expired, incorrect, or too many attempts
     *                      have been made
     */
    public void verifyRegisterOtp(String phoneNumber, String otpCode) {
        String storedHash = redisTemplate.opsForValue().get(OTP_PREFIX + phoneNumber);
        if (storedHash == null) {
            throw new AppException("AUTH_OTP_EXPIRED", "OTP expired", HttpStatus.BAD_REQUEST);
        }

        if (!storedHash.equals(hashOtp(phoneNumber, otpCode))) {
            Long attempts = redisTemplate.opsForValue().increment(ATTEMPT_PREFIX + phoneNumber);
            redisTemplate.expire(ATTEMPT_PREFIX + phoneNumber, Duration.ofSeconds(properties.otp().ttlSeconds()));
            if (attempts != null && attempts >= properties.otp().maxAttempts()) {
                clearRegisterOtp(phoneNumber);
                throw new AppException("AUTH_OTP_LOCKED", "Too many OTP attempts", HttpStatus.TOO_MANY_REQUESTS);
            }
            throw new AppException("AUTH_OTP_INVALID", "OTP is incorrect", HttpStatus.BAD_REQUEST);
        }
    }

    /**
     * Clears the OTP, attempt count, and pending registration status for the given
     * phone number.
     *
     * @param phoneNumber the phone number for which to clear the OTP and related
     *                    data
     */
    public void clearRegisterOtp(String phoneNumber) {
        redisTemplate.delete(OTP_PREFIX + phoneNumber);
        redisTemplate.delete(ATTEMPT_PREFIX + phoneNumber);
        redisTemplate.delete(PENDING_PREFIX + phoneNumber);
    }

    /**
     * Clears the pending registration status for the given phone number after an
     * SMS failure.
     *
     * @param phoneNumber the phone number for which to clear the pending
     *                    registration status
     */
    public void clearPendingAfterSmsFailure(String phoneNumber) {
        clearRegisterOtp(phoneNumber);
    }

    /**
     * Checks if there is a pending registration for the given phone number.
     *
     * @param phoneNumber the phone number to check for pending registration
     * @return true if there is a pending registration, false otherwise
     */
    public boolean hasPendingRegistration(String phoneNumber) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(PENDING_PREFIX + phoneNumber));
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
     * Hashes the OTP using SHA-256 along with the phone number.
     *
     * @param phoneNumber the phone number associated with the OTP
     * @param otpCode     the OTP code to hash
     * @return the hashed OTP as a string
     */
    private String hashOtp(String phoneNumber, String otpCode) {
        return HashUtils.sha256(phoneNumber + ":" + otpCode);
    }
}
