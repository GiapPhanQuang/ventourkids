package com.ventourkids.features.identity.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.common.validation.PasswordValidator;
import com.ventourkids.common.validation.PhoneNumberValidator;
import com.ventourkids.features.identity.config.AuthProperties;
import com.ventourkids.features.identity.dto.AccountResponse;
import com.ventourkids.features.identity.dto.AuthRequestContext;
import com.ventourkids.features.identity.dto.AuthSessionResponse;
import com.ventourkids.features.identity.dto.AuthTokensResponse;
import com.ventourkids.features.identity.dto.LoginRequest;
import com.ventourkids.features.identity.dto.RegisterOtpSendRequest;
import com.ventourkids.features.identity.dto.RegisterRequest;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.AccountRole;
import com.ventourkids.features.identity.entity.AccountRoleAssignment;
import com.ventourkids.features.identity.entity.AccountStatus;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.features.identity.repository.AccountPermissionRepository;
import com.ventourkids.features.identity.repository.AccountRoleAssignmentRepository;
import com.ventourkids.features.identity.repository.RoleRepository;
import com.ventourkids.integration.sms.SmsClient;
import com.ventourkids.security.jwt.JwtBlacklistService;
import com.ventourkids.security.jwt.JwtTokenProvider;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Service for handling authentication-related operations.
 */
@Service
public class AuthService {
    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$",
            Pattern.CASE_INSENSITIVE);

    private final AccountRepository accountRepository;
    private final AccountPermissionRepository accountPermissionRepository;
    private final AccountRoleAssignmentRepository accountRoleAssignmentRepository;
    private final RoleRepository roleRepository;
    private final PhoneNumberValidator phoneNumberValidator;
    private final PasswordValidator passwordValidator;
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
            AccountPermissionRepository accountPermissionRepository,
            AccountRoleAssignmentRepository accountRoleAssignmentRepository,
            RoleRepository roleRepository,
            PhoneNumberValidator phoneNumberValidator,
            PasswordValidator passwordValidator,
            PasswordEncoder passwordEncoder,
            OtpService otpService,
            SmsClient smsClient,
            RateLimitService rateLimitService,
            AuthProperties authProperties,
            JwtTokenProvider jwtTokenProvider,
            RefreshTokenService refreshTokenService,
            JwtBlacklistService jwtBlacklistService) {
        this.accountRepository = accountRepository;
        this.accountPermissionRepository = accountPermissionRepository;
        this.accountRoleAssignmentRepository = accountRoleAssignmentRepository;
        this.roleRepository = roleRepository;
        this.phoneNumberValidator = phoneNumberValidator;
        this.passwordValidator = passwordValidator;
        this.passwordEncoder = passwordEncoder;
        this.otpService = otpService;
        this.smsClient = smsClient;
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
        String phoneNumber = phoneNumberValidator.requireE164(request.phoneNumber());
        ensurePhoneAvailable(phoneNumber);

        rateLimitService.check(
                "rate:auth:register:" + context.ipAddress() + ":" + phoneNumber,
                authProperties.rateLimit().register(),
                authProperties.rateLimit().windowSeconds());

        String otp = otpService.createRegisterOtp(phoneNumber);
        try {
            smsClient.sendOtp(phoneNumber, otp);
        } catch (RuntimeException exception) {
            otpService.clearPendingAfterSmsFailure(phoneNumber);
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
        String email = normalizeOptionalEmail(request.email());
        passwordValidator.validate(request.password());
        ensurePhoneAvailable(phoneNumber);
        ensureEmailAvailable(email);

        if (!otpService.hasPendingRegistration(phoneNumber)) {
            throw new AppException("AUTH_OTP_EXPIRED", "OTP expired", HttpStatus.BAD_REQUEST);
        }
        otpService.verifyRegisterOtp(phoneNumber, request.otpCode());

        Account account = new Account();
        account.setPhoneNumber(phoneNumber);
        account.setEmail(email);
        account.setFullName(fullName);
        account.setPasswordHash(passwordEncoder.encode(request.password()));
        account.setRole(AccountRole.PARENT);
        account.setStatus(AccountStatus.ACTIVE);
        Account saved = accountRepository.save(account);
        assignSystemRole(saved, AccountRole.PARENT);
        otpService.clearRegisterOtp(phoneNumber);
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
        LoginIdentifier loginIdentifier = normalizeLoginIdentifier(request.identifier());
        rateLimitService.check(
                "rate:auth:login:" + context.ipAddress() + ":" + loginIdentifier.value(),
                authProperties.rateLimit().login(),
                authProperties.rateLimit().windowSeconds());

        Account account = findByLoginIdentifier(loginIdentifier)
                .orElseThrow(this::badCredentials);
        if (!passwordEncoder.matches(request.password(), account.getPasswordHash())) {
            throw badCredentials();
        }
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new AppException("AUTH_ACCOUNT_INACTIVE", "Account is not active", HttpStatus.FORBIDDEN);
        }

        String accessToken = generateAccessToken(account);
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
    public AuthTokensResponse refresh(String refreshToken, String oldAccessToken) {
        RefreshTokenService.RotatedRefreshToken rotated = refreshTokenService.rotate(refreshToken);
        String accessToken = generateAccessToken(rotated.account());
        jwtTokenProvider.extractJti(oldAccessToken == null ? "" : oldAccessToken)
                .ifPresent(jti -> jwtBlacklistService.blacklist(jti, jwtTokenProvider.getAccessTtlSeconds()));
        return new AuthTokensResponse(accessToken, rotated.refreshToken(), "Bearer",
                jwtTokenProvider.getAccessTtlSeconds());
    }

    /**
     * Logout the user by blacklisting the access token and revoking the refresh
     * token.
     *
     * @param accessToken  the access token to be blacklisted
     * @param refreshToken the refresh token to be revoked
     */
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

    /**
     * Returns the current account and permissions after server-side authentication.
     *
     * @param accountId the authenticated account identifier from the JWT subject
     * @return the current authenticated session
     */
    @Transactional(readOnly = true)
    public AuthSessionResponse getSession(UUID accountId) {
        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> new AppException("AUTH_SESSION_INVALID", "Session account not found",
                        HttpStatus.UNAUTHORIZED));
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new AppException("AUTH_ACCOUNT_INACTIVE", "Account is not active", HttpStatus.FORBIDDEN);
        }
        return new AuthSessionResponse(
                account.getId(),
                account.getPhoneNumber(),
                account.getEmail(),
                account.getFullName(),
                account.getRole(),
                resolvePermissions(account.getId()));
    }

    /**
     * Generates an access token from the permissions currently stored in the RBAC
     * tables. Permission changes therefore take effect on the next token issue.
     */
    private String generateAccessToken(Account account) {
        return jwtTokenProvider.generateAccessToken(account, resolvePermissions(account.getId()));
    }

    private List<String> resolvePermissions(UUID accountId) {
        return accountPermissionRepository.findPermissionCodesByAccountId(accountId);
    }

    private void assignSystemRole(Account account, AccountRole accountRole) {
        var role = roleRepository.findByCode(accountRole.name())
                .orElseThrow(() -> new AppException("AUTH_ROLE_CONFIG_MISSING", "System role is not configured",
                        HttpStatus.INTERNAL_SERVER_ERROR));
        AccountRoleAssignment assignment = new AccountRoleAssignment();
        assignment.setAccount(account);
        assignment.setRole(role);
        accountRoleAssignmentRepository.save(assignment);
    }

    /**
     * Ensure that the provided phone number is not already registered.
     *
     * @param phoneNumber the phone number to check
     */
    private void ensurePhoneAvailable(String phoneNumber) {
        if (accountRepository.existsByPhoneNumber(phoneNumber)) {
            throw new AppException("AUTH_PHONE_EXISTS", "Phone number already registered", HttpStatus.CONFLICT);
        }
    }

    /**
     * Ensure that the provided email is not already registered.
     *
     * @param email the email to check
     */
    private void ensureEmailAvailable(String email) {
        if (StringUtils.hasText(email) && accountRepository.existsByEmailIgnoreCase(email)) {
            throw new AppException("AUTH_EMAIL_EXISTS", "Email already registered", HttpStatus.CONFLICT);
        }
    }

    /**
     * Normalize and validate the full name.
     *
     * @param fullName the full name to normalize
     * @return the normalized full name
     */
    private String normalizeFullName(String fullName) {
        String value = fullName == null ? "" : fullName.trim();
        if (!StringUtils.hasText(value)) {
            throw new AppException("VALIDATION_FAILED", "Full name is required", HttpStatus.BAD_REQUEST);
        }
        if (value.length() > 120) {
            throw new AppException("VALIDATION_FAILED", "Full name must be at most 120 characters",
                    HttpStatus.BAD_REQUEST);
        }
        return value;
    }

    /**
     * Normalize and validate the optional email.
     *
     * @param email the email to normalize
     * @return the normalized email or null if not provided
     */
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

    /**
     * Normalize the login identifier (phone number or email).
     *
     * @param identifier the login identifier to normalize
     * @return a LoginIdentifier object containing the type and normalized value
     */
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

    /**
     * Find an account by the provided login identifier (phone number or email).
     *
     * @param identifier the login identifier
     * @return an Optional containing the found account, or empty if not found
     */
    private java.util.Optional<Account> findByLoginIdentifier(LoginIdentifier identifier) {
        if (identifier.type() == LoginIdentifierType.EMAIL) {
            return accountRepository.findByEmailIgnoreCase(identifier.value());
        }
        return accountRepository.findByPhoneNumber(identifier.value());
    }

    /**
     * Reject the role if it is provided, as public registration cannot assign
     * roles.
     *
     * @param role the role to check
     */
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
                HttpStatus.UNAUTHORIZED);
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
                account.getStatus());
    }

    /**
     * Enum representing the type of login identifier (phone or email).
     */
    private enum LoginIdentifierType {
        PHONE,
        EMAIL
    }

    /**
     * Record representing a login identifier with its type and value.
     */
    private record LoginIdentifier(LoginIdentifierType type, String value) {
    }
}
