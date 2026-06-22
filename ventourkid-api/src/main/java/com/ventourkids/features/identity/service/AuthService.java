package com.ventourkids.features.identity.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.common.util.HashUtils;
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
import com.ventourkids.integration.email.EmailClient;
import com.ventourkids.security.jwt.JwtBlacklistService;
import com.ventourkids.security.jwt.JwtTokenProvider;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Service for handling authentication-related operations.
 */
@Service
public class AuthService {
    private static final String CURRENT_TERMS_VERSION = "2026-06-22-v1";
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final Pattern PASSWORD_PATTERN = Pattern.compile(
            "^(?=.{8,30}$)(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[-!@#$%^&*()+?]).*$"
    );

    private final AccountRepository accountRepository;
    private final PhoneNumberValidator phoneNumberValidator;
    private final PasswordValidator passwordValidator;
    private final PasswordEncoder passwordEncoder;
    private final OtpService otpService;
    private final EmailClient emailClient;
    private final RateLimitService rateLimitService;
    private final AuthProperties authProperties;
    private final JwtTokenProvider jwtTokenProvider;
    private final RefreshTokenService refreshTokenService;
    private final JwtBlacklistService jwtBlacklistService;

    public AuthService(
            AccountRepository accountRepository,
            PhoneNumberValidator phoneNumberValidator,
            PasswordValidator passwordValidator,
            PasswordEncoder passwordEncoder,
            OtpService otpService,
            EmailClient emailClient,
            RateLimitService rateLimitService,
            AuthProperties authProperties,
            JwtTokenProvider jwtTokenProvider,
            RefreshTokenService refreshTokenService,
            JwtBlacklistService jwtBlacklistService) {
        this.accountRepository = accountRepository;
        this.phoneNumberValidator = phoneNumberValidator;
        this.passwordValidator = passwordValidator;
        this.passwordEncoder = passwordEncoder;
        this.otpService = otpService;
        this.emailClient = emailClient;
        this.rateLimitService = rateLimitService;
        this.authProperties = authProperties;
        this.jwtTokenProvider = jwtTokenProvider;
        this.refreshTokenService = refreshTokenService;
        this.jwtBlacklistService = jwtBlacklistService;
    }

    /**
     * Send register OTP by phone number.
     *
     * @param request the request containing the phone number
     * @param context the authentication request context
     */
    public void sendRegisterOtp(RegisterOtpSendRequest request, AuthRequestContext context) {
        rejectRole(request.role());
        String email = normalizeRequiredEmail(request.email());
        ensureEmailAvailable(email);

        rateLimitService.check(
                "rate:auth:register:" + context.ipAddress() + ":" + email,
                authProperties.rateLimit().register(),
                authProperties.rateLimit().windowSeconds());

        String otp = otpService.createRegisterOtp(email);
        try {
            emailClient.sendOtp(email, otp);
        } catch (RuntimeException exception) {
            otpService.clearPendingAfterDeliveryFailure(email);
            throw exception;
        }
    }

    /**
     * Register a new account after OTP verification.
     *
     * @param request the request containing account registration details
     * @return the registered account response
     */
    @Transactional
    public AccountResponse register(RegisterRequest request) {
        rejectRole(request.role());
        String phoneNumber = phoneNumberValidator.requireE164(request.phoneNumber());
        String fullName = normalizeFullName(request.fullName());
        String email = normalizeRequiredEmail(request.email());
        validatePassword(request.password());
        validateTermsAccepted(request.termsAccepted());
        ensurePhoneAvailable(phoneNumber);
        ensureEmailAvailable(email);

        if (!otpService.hasPendingRegistration(email)) {
            throw new AppException("AUTH_OTP_EXPIRED", "OTP expired", HttpStatus.BAD_REQUEST);
        }
        otpService.verifyRegisterOtp(email, request.otpCode());

        Account account = new Account();
        account.setPhoneNumber(phoneNumber);
        account.setEmail(email);
        account.setFullName(fullName);
        account.setPasswordHash(passwordEncoder.encode(request.password()));
        account.setRole(AccountRole.PARENT);
        account.setStatus(AccountStatus.ACTIVE);
        account.setTermsAcceptedAt(Instant.now());
        account.setTermsVersion(CURRENT_TERMS_VERSION);
        Account saved = accountRepository.save(account);
        otpService.clearRegisterOtp(email);
        return toAccountResponse(saved);
    }

    /**
     * Authenticate a user and generate authentication tokens.
     *
     * @param request the login request
     * @param context the authentication request context
     * @return the authentication tokens response
     */
    @Transactional
    public AuthTokensResponse login(LoginRequest request, AuthRequestContext context) {
        LoginIdentifier identifier = normalizeLoginIdentifier(request.identifier());
        rateLimitService.check(
                "rate:auth:login:" + context.ipAddress() + ":" + identifier.value(),
                authProperties.rateLimit().login(),
                authProperties.rateLimit().windowSeconds());

        Account account = findByLoginIdentifier(identifier).orElseThrow(this::badCredentials);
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
                context.userAgent());
        return new AuthTokensResponse(accessToken, refreshToken, "Bearer", jwtTokenProvider.getAccessTtlSeconds());
    }

    /**
     * Refresh the access token using the refresh token.
     *
     * @param refreshToken   the refresh token
     * @param oldAccessToken the old access token (optional)
     * @return the new authentication tokens response
     */
    @Transactional
    public AuthTokensResponse refresh(String refreshToken, String oldAccessToken, AuthRequestContext context) {
        rateLimitService.check(
                "rate:auth:refresh:" + HashUtils.sha256(refreshToken),
                authProperties.rateLimit().refresh(),
                authProperties.rateLimit().windowSeconds()
        );

        RefreshTokenService.RotatedRefreshToken rotated = refreshTokenService.rotate(refreshToken);
        if (rotated.account().getStatus() != AccountStatus.ACTIVE) {
            refreshTokenService.revokeAll(rotated.account());
            throw new AppException("AUTH_ACCOUNT_INACTIVE", "Account is not active", HttpStatus.FORBIDDEN);
        }

        String accessToken = jwtTokenProvider.generateAccessToken(rotated.account());
        jwtTokenProvider.extractJti(oldAccessToken == null ? "" : oldAccessToken)
                .ifPresent(jti -> jwtBlacklistService.blacklist(jti, jwtTokenProvider.getAccessTtlSeconds()));
        return new AuthTokensResponse(accessToken, rotated.refreshToken(), "Bearer",
                jwtTokenProvider.getAccessTtlSeconds());
    }

    @Transactional
    public void logout(String accessToken, String refreshToken) {
        if (StringUtils.hasText(accessToken)) {
            jwtTokenProvider.extractJti(accessToken)
                    .ifPresent(jti -> jwtBlacklistService.blacklist(jti, jwtTokenProvider.getAccessTtlSeconds()));
        }
        if (StringUtils.hasText(refreshToken)) {
            refreshTokenService.revoke(refreshToken);
        }
    }

    private void ensurePhoneAvailable(String phoneNumber) {
        if (accountRepository.existsByPhoneNumber(phoneNumber)) {
            throw new AppException("AUTH_PHONE_EXISTS", "Phone number already registered", HttpStatus.CONFLICT);
        }
    }

    private void ensureEmailAvailable(String email) {
        if (StringUtils.hasText(email) && accountRepository.existsByEmailIgnoreCase(email)) {
            throw new AppException("AUTH_EMAIL_EXISTS", "Email already registered", HttpStatus.CONFLICT);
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

    private String normalizeOptionalEmail(String email) {
        String value = email == null ? "" : email.trim();
        if (!StringUtils.hasText(value)) {
            return null;
        }
        if (value.length() > 254 || !EMAIL_PATTERN.matcher(value).matches()) {
            throw new AppException("VALIDATION_FAILED", "Email is invalid", HttpStatus.BAD_REQUEST);
        }
        return value.toLowerCase();
    }

    private String normalizeRequiredEmail(String email) {
        String value = normalizeOptionalEmail(email);
        if (!StringUtils.hasText(value)) {
            throw new AppException("VALIDATION_FAILED", "Email is required", HttpStatus.BAD_REQUEST);
        }
        return value;
    }

    private void validatePassword(String password) {
        if (password == null || !PASSWORD_PATTERN.matcher(password).matches()) {
            throw new AppException(
                    "VALIDATION_FAILED",
                    "Password must be 8-30 characters and contain uppercase, lowercase, number and allowed special character",
                    HttpStatus.BAD_REQUEST
            );
        }
    }

    private void validateTermsAccepted(boolean termsAccepted) {
        if (!termsAccepted) {
            throw new AppException(
                    "VALIDATION_FAILED",
                    "Terms and Conditions must be accepted",
                    HttpStatus.BAD_REQUEST
            );
        }
    }

    private LoginIdentifier normalizeLoginIdentifier(String identifier) {
        String value = identifier == null ? "" : identifier.trim();
        if (!StringUtils.hasText(value)) {
            throw new AppException("VALIDATION_FAILED", "Phone number or email is required", HttpStatus.BAD_REQUEST);
        }
        if (value.contains("@")) {
            return new LoginIdentifier(LoginIdentifierType.EMAIL, normalizeOptionalEmail(value));
        }
        return new LoginIdentifier(LoginIdentifierType.PHONE, phoneNumberValidator.requireE164(value));
    }

    private Optional<Account> findByLoginIdentifier(LoginIdentifier identifier) {
        if (identifier.type() == LoginIdentifierType.EMAIL) {
            return accountRepository.findByEmailIgnoreCase(identifier.value());
        }
        return accountRepository.findByPhoneNumber(identifier.value());
    }

    private void rejectRole(String role) {
        if (StringUtils.hasText(role)) {
            throw new AppException("AUTH_ROLE_NOT_ALLOWED", "Public register cannot assign role",
                    HttpStatus.BAD_REQUEST);
        }
    }

    /**
     * Create an AppException for bad credentials.
     *
     * @return an AppException indicating incorrect phone/email or password
     */
    private AppException badCredentials() {
        return new AppException(
                "AUTH_BAD_CREDENTIALS",
                "Incorrect phone/email or password",
                HttpStatus.UNAUTHORIZED
        );
    }

    /**
     * Convert an Account entity to an AccountResponse DTO.
     *
     * @param account the account entity to convert
     * @return the corresponding AccountResponse DTO
     */
    private AccountResponse toAccountResponse(Account account) {
        return new AccountResponse(
                account.getId(),
                account.getPhoneNumber(),
                account.getEmail(),
                account.getFullName(),
                account.getRole(),
                account.getStatus()
        );
    }

    private enum LoginIdentifierType {
        PHONE,
        EMAIL
    }

    private record LoginIdentifier(LoginIdentifierType type, String value) {
    }
}
