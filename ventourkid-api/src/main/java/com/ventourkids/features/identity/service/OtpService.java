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

    public String createRegisterOtp(String recipient) {
        if (Boolean.TRUE.equals(redisTemplate.hasKey(COOLDOWN_PREFIX + recipient))) {
            throw new AppException(
                    "AUTH_OTP_RESEND_TOO_SOON",
                    "OTP resend cooldown is active",
                    HttpStatus.TOO_MANY_REQUESTS);
        }

        String otp = generateOtp(properties.otp().length());
        Duration otpTtl = Duration.ofSeconds(properties.otp().ttlSeconds());
        redisTemplate.opsForValue().set(OTP_PREFIX + recipient, hashOtp(recipient, otp), otpTtl);
        redisTemplate.delete(ATTEMPT_PREFIX + recipient);
        redisTemplate.opsForValue().set(PENDING_PREFIX + recipient, "pending", otpTtl);
        redisTemplate.opsForValue().set(
                COOLDOWN_PREFIX + recipient,
                "locked",
                Duration.ofSeconds(properties.otp().resendCooldownSeconds()));
        return otp;
    }

    public void verifyRegisterOtp(String recipient, String otpCode) {
        String storedHash = redisTemplate.opsForValue().get(OTP_PREFIX + recipient);
        if (storedHash == null) {
            throw new AppException("AUTH_OTP_EXPIRED", "OTP expired", HttpStatus.BAD_REQUEST);
        }

        if (!storedHash.equals(hashOtp(recipient, otpCode))) {
            Long attempts = redisTemplate.opsForValue().increment(ATTEMPT_PREFIX + recipient);
            redisTemplate.expire(ATTEMPT_PREFIX + recipient, Duration.ofSeconds(properties.otp().ttlSeconds()));
            if (attempts != null && attempts >= properties.otp().maxAttempts()) {
                clearRegisterOtp(recipient);
                throw new AppException("AUTH_OTP_LOCKED", "Too many OTP attempts", HttpStatus.TOO_MANY_REQUESTS);
            }
            throw new AppException("AUTH_OTP_INVALID", "OTP is incorrect", HttpStatus.BAD_REQUEST);
        }
    }

    public void clearRegisterOtp(String recipient) {
        redisTemplate.delete(OTP_PREFIX + recipient);
        redisTemplate.delete(ATTEMPT_PREFIX + recipient);
        redisTemplate.delete(PENDING_PREFIX + recipient);
    }

    public void clearPendingAfterDeliveryFailure(String recipient) {
        clearRegisterOtp(recipient);
    }

    public boolean hasPendingRegistration(String recipient) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(PENDING_PREFIX + recipient));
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

    private String hashOtp(String recipient, String otpCode) {
        return HashUtils.sha256(recipient + ":" + otpCode);
    }
}
