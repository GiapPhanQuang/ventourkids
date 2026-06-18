package com.ventourkids.features.identity.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.common.validation.PhoneNumberValidator;
import com.ventourkids.features.identity.config.AuthProperties;
import com.ventourkids.features.identity.dto.AccountResponse;
import com.ventourkids.features.identity.dto.AuthRequestContext;
import com.ventourkids.features.identity.dto.AuthTokensResponse;
import com.ventourkids.features.identity.dto.LoginRequest;
import com.ventourkids.features.identity.dto.RegisterOtpSendRequest;
import com.ventourkids.features.identity.dto.RegisterRequest;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.AccountRole;
import com.ventourkids.features.identity.entity.AccountStatus;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.integration.sms.SmsClient;
import com.ventourkids.security.jwt.JwtBlacklistService;
import com.ventourkids.security.jwt.JwtTokenProvider;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.regex.Pattern;

@Service
public class AuthService {
    private static final Pattern PASSWORD_PATTERN = Pattern.compile(
            "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9]).{8,}$"
    );

    private final AccountRepository accountRepository;
    private final PhoneNumberValidator phoneNumberValidator;
    private final PasswordEncoder passwordEncoder;
    private final OtpService otpService;
    private final SmsClient smsClient;
    private final RateLimitService rateLimitService;
    private final AuthProperties authProperties;
    private final JwtTokenProvider jwtTokenProvider;
    private final RefreshTokenService refreshTokenService;
    private final JwtBlacklistService jwtBlacklistService;

    public AuthService(
            AccountRepository accountRepository,
            PhoneNumberValidator phoneNumberValidator,
            PasswordEncoder passwordEncoder,
            OtpService otpService,
            SmsClient smsClient,
            RateLimitService rateLimitService,
            AuthProperties authProperties,
            JwtTokenProvider jwtTokenProvider,
            RefreshTokenService refreshTokenService,
            JwtBlacklistService jwtBlacklistService
    ) {
        this.accountRepository = accountRepository;
        this.phoneNumberValidator = phoneNumberValidator;
        this.passwordEncoder = passwordEncoder;
        this.otpService = otpService;
        this.smsClient = smsClient;
        this.rateLimitService = rateLimitService;
        this.authProperties = authProperties;
        this.jwtTokenProvider = jwtTokenProvider;
        this.refreshTokenService = refreshTokenService;
        this.jwtBlacklistService = jwtBlacklistService;
    }

    public void sendRegisterOtp(RegisterOtpSendRequest request, AuthRequestContext context) {
        rejectRole(request.role());
        String phoneNumber = phoneNumberValidator.requireE164(request.phoneNumber());
        String fullName = normalizeFullName(request.fullName());
        validatePassword(request.password());
        ensurePhoneAvailable(phoneNumber);

        rateLimitService.check(
                "rate:auth:register:" + context.ipAddress() + ":" + phoneNumber,
                authProperties.rateLimit().register(),
                authProperties.rateLimit().windowSeconds()
        );

        String otp = otpService.createRegisterOtp(phoneNumber, fullName);
        try {
            smsClient.sendOtp(phoneNumber, otp);
        } catch (RuntimeException exception) {
            otpService.clearPendingAfterSmsFailure(phoneNumber);
            throw exception;
        }
    }

    @Transactional
    public AccountResponse register(RegisterRequest request) {
        rejectRole(request.role());
        String phoneNumber = phoneNumberValidator.requireE164(request.phoneNumber());
        String fullName = normalizeFullName(request.fullName());
        validatePassword(request.password());
        ensurePhoneAvailable(phoneNumber);

        if (!otpService.hasPendingRegistration(phoneNumber)) {
            throw new AppException("AUTH_OTP_EXPIRED", "OTP expired", HttpStatus.BAD_REQUEST);
        }
        otpService.verifyRegisterOtp(phoneNumber, request.otpCode());

        Account account = new Account();
        account.setPhoneNumber(phoneNumber);
        account.setFullName(fullName);
        account.setPasswordHash(passwordEncoder.encode(request.password()));
        account.setRole(AccountRole.PARENT);
        account.setStatus(AccountStatus.ACTIVE);
        Account saved = accountRepository.save(account);
        otpService.clearRegisterOtp(phoneNumber);
        return toAccountResponse(saved);
    }

    @Transactional
    public AuthTokensResponse login(LoginRequest request, AuthRequestContext context) {
        String phoneNumber = phoneNumberValidator.requireE164(request.phoneNumber());
        rateLimitService.check(
                "rate:auth:login:" + context.ipAddress() + ":" + phoneNumber,
                authProperties.rateLimit().login(),
                authProperties.rateLimit().windowSeconds()
        );

        Account account = accountRepository.findByPhoneNumber(phoneNumber)
                .orElseThrow(this::badCredentials);
        if (!passwordEncoder.matches(request.password(), account.getPasswordHash())) {
            throw badCredentials();
        }
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new AppException("AUTH_ACCOUNT_INACTIVE", "Account is not active", HttpStatus.FORBIDDEN);
        }

        String accessToken = jwtTokenProvider.generateAccessToken(account);
        String refreshToken = refreshTokenService.create(
                account,
                request.deviceId(),
                context.ipAddress(),
                context.userAgent()
        );
        return new AuthTokensResponse(accessToken, refreshToken, "Bearer", jwtTokenProvider.getAccessTtlSeconds());
    }

    @Transactional
    public AuthTokensResponse refresh(String refreshToken, String oldAccessToken) {
        RefreshTokenService.RotatedRefreshToken rotated = refreshTokenService.rotate(refreshToken);
        String accessToken = jwtTokenProvider.generateAccessToken(rotated.account());
        jwtTokenProvider.extractJti(oldAccessToken == null ? "" : oldAccessToken)
                .ifPresent(jti -> jwtBlacklistService.blacklist(jti, jwtTokenProvider.getAccessTtlSeconds()));
        return new AuthTokensResponse(accessToken, rotated.refreshToken(), "Bearer", jwtTokenProvider.getAccessTtlSeconds());
    }

    private void ensurePhoneAvailable(String phoneNumber) {
        if (accountRepository.existsByPhoneNumber(phoneNumber)) {
            throw new AppException("AUTH_PHONE_EXISTS", "Phone number already registered", HttpStatus.CONFLICT);
        }
    }

    private String normalizeFullName(String fullName) {
        String value = fullName == null ? "" : fullName.trim();
        if (!StringUtils.hasText(value)) {
            throw new AppException("VALIDATION_FAILED", "Full name is required", HttpStatus.BAD_REQUEST);
        }
        if (value.length() > 120) {
            throw new AppException("VALIDATION_FAILED", "Full name must be at most 120 characters", HttpStatus.BAD_REQUEST);
        }
        return value;
    }

    private void validatePassword(String password) {
        if (password == null || !PASSWORD_PATTERN.matcher(password).matches()) {
            throw new AppException(
                    "VALIDATION_FAILED",
                    "Password must contain uppercase, lowercase, number, special character and at least 8 characters",
                    HttpStatus.BAD_REQUEST
            );
        }
    }

    private void rejectRole(String role) {
        if (StringUtils.hasText(role)) {
            throw new AppException("AUTH_ROLE_NOT_ALLOWED", "Public register cannot assign role", HttpStatus.BAD_REQUEST);
        }
    }

    private AppException badCredentials() {
        return new AppException(
                "AUTH_BAD_CREDENTIALS",
                "Incorrect phone number or password",
                HttpStatus.UNAUTHORIZED
        );
    }

    private AccountResponse toAccountResponse(Account account) {
        return new AccountResponse(
                account.getId(),
                account.getPhoneNumber(),
                account.getFullName(),
                account.getRole(),
                account.getStatus()
        );
    }
}
