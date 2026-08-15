package com.ventourkids.features.identity.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.common.util.HashUtils;
import com.ventourkids.common.validation.PasswordValidator;
import com.ventourkids.common.validation.PhoneNumberValidator;
import com.ventourkids.features.identity.config.AuthProperties;
import com.ventourkids.features.identity.dto.AccountResponse;
import com.ventourkids.features.identity.dto.AuthRequestContext;
import com.ventourkids.features.identity.dto.AuthSessionResponse;
import com.ventourkids.features.identity.dto.AuthTokensResponse;
import com.ventourkids.features.identity.dto.LoginRequest;
import com.ventourkids.features.identity.dto.PasswordResetOtpSendRequest;
import com.ventourkids.features.identity.dto.RegisterOtpSendRequest;
import com.ventourkids.features.identity.dto.RegisterRequest;
import com.ventourkids.features.identity.dto.ResetPasswordRequest;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.AccountRole;
import com.ventourkids.features.identity.entity.AccountRoleAssignment;
import com.ventourkids.features.identity.entity.AccountRoleId;
import com.ventourkids.features.identity.entity.AccountStatus;
import com.ventourkids.features.identity.entity.AuthProvider;
import com.ventourkids.features.identity.entity.UserProfile;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.features.identity.repository.AccountPermissionRepository;
import com.ventourkids.features.identity.repository.AccountRoleAssignmentRepository;
import com.ventourkids.features.identity.repository.RoleRepository;
import com.ventourkids.features.identity.repository.UserProfileRepository;
import com.ventourkids.integration.email.EmailClient;
import com.ventourkids.integration.sms.SmsClient;
import com.ventourkids.security.jwt.JwtBlacklistService;
import com.ventourkids.security.jwt.JwtTokenProvider;
import com.ventourkids.security.jwt.GoogleTokenProvider;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Service for handling authentication-related operations.
 */
@Service
public class AuthService {
    private static final String CURRENT_TERMS_VERSION = "2026-06-22-v1";
    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$",
            Pattern.CASE_INSENSITIVE);

    private final AccountRepository accountRepository;
    private final AccountPermissionRepository accountPermissionRepository;
    private final AccountRoleAssignmentRepository accountRoleAssignmentRepository;
    private final UserProfileRepository userProfileRepository;
    private final RoleRepository roleRepository;
    private final PhoneNumberValidator phoneNumberValidator;
    private final PasswordValidator passwordValidator;
    private final PasswordEncoder passwordEncoder;
    private final OtpService otpService;
    private final EmailClient emailClient;
    private final SmsClient smsClient;
    private final RateLimitService rateLimitService;
    private final AuthProperties authProperties;
    private final JwtTokenProvider jwtTokenProvider;
    private final RefreshTokenService refreshTokenService;
    private final JwtBlacklistService jwtBlacklistService;
    private final GoogleTokenProvider googleTokenProvider;

    public AuthService(
            AccountRepository accountRepository,
            AccountPermissionRepository accountPermissionRepository,
            AccountRoleAssignmentRepository accountRoleAssignmentRepository,
            UserProfileRepository userProfileRepository,
            RoleRepository roleRepository,
            PhoneNumberValidator phoneNumberValidator,
            PasswordValidator passwordValidator,
            PasswordEncoder passwordEncoder,
            OtpService otpService,
            EmailClient emailClient,
            SmsClient smsClient,
            RateLimitService rateLimitService,
            AuthProperties authProperties,
            JwtTokenProvider jwtTokenProvider,
            RefreshTokenService refreshTokenService,
            JwtBlacklistService jwtBlacklistService,
            GoogleTokenProvider googleTokenProvider) {
        this.accountRepository = accountRepository;
        this.accountPermissionRepository = accountPermissionRepository;
        this.accountRoleAssignmentRepository = accountRoleAssignmentRepository;
        this.userProfileRepository = userProfileRepository;
        this.roleRepository = roleRepository;
        this.phoneNumberValidator = phoneNumberValidator;
        this.passwordValidator = passwordValidator;
        this.passwordEncoder = passwordEncoder;
        this.otpService = otpService;
        this.emailClient = emailClient;
        this.smsClient = smsClient;
        this.rateLimitService = rateLimitService;
        this.authProperties = authProperties;
        this.jwtTokenProvider = jwtTokenProvider;
        this.refreshTokenService = refreshTokenService;
        this.jwtBlacklistService = jwtBlacklistService;
        this.googleTokenProvider = googleTokenProvider;
    }

    /**
     * Send a registration OTP through the channel selected by the identifier.
     *
     * @param request the request containing an email address or phone number
     * @param context the authentication request context
     */
    public void sendRegisterOtp(RegisterOtpSendRequest request, AuthRequestContext context) {
        rejectRole(request.role());
        RegistrationIdentifier identifier = normalizeRegistrationIdentifier(request.identifier());
        ensureIdentifierAvailable(identifier);

        rateLimitService.check(
                "rate:auth:register:" + context.ipAddress() + ":" + identifier.value(),
                authProperties.rateLimit().register(),
                authProperties.rateLimit().windowSeconds());

        String otp = otpService.createRegisterOtp(identifier.value());
        try {
            if (identifier.type() == LoginIdentifierType.EMAIL) {
                emailClient.sendOtp(identifier.value(), otp);
            } else {
                smsClient.sendOtp(identifier.value(), otp);
            }
        } catch (RuntimeException exception) {
            otpService.clearPendingAfterDeliveryFailure(identifier.value());
            throw exception;
        }
    }

    public void sendPasswordResetOtp(PasswordResetOtpSendRequest request, AuthRequestContext context) {
        String email = normalizeRequiredEmail(request.email());

        rateLimitService.check(
                "rate:auth:password-reset:" + context.ipAddress() + ":" + email,
                authProperties.rateLimit().register(),
                authProperties.rateLimit().windowSeconds());

        java.util.Optional<Account> account = accountRepository.findByEmailIgnoreCase(email);
        if (account.isEmpty()
                || !canResetPassword(account.get())
                || account.get().getStatus() != AccountStatus.ACTIVE) {
            return;
        }

        String otp = otpService.createPasswordResetOtp(email);
        try {
            emailClient.sendPasswordResetOtp(email, otp);
        } catch (RuntimeException exception) {
            otpService.clearPasswordResetAfterDeliveryFailure(email);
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
        RegistrationIdentifier identifier = normalizeRegistrationIdentifier(request.identifier());
        String fullName = normalizeFullName(request.fullName());
        passwordValidator.validate(request.password());
        validateTermsAccepted(request.termsAccepted());
        ensureIdentifierAvailable(identifier);

        if (!otpService.hasPendingRegistration(identifier.value())) {
            throw new AppException("AUTH_OTP_EXPIRED", "OTP expired", HttpStatus.BAD_REQUEST);
        }
        otpService.verifyRegisterOtp(identifier.value(), request.otpCode());

        Account account = new Account();
        if (identifier.type() == LoginIdentifierType.EMAIL) {
            account.setEmail(identifier.value());
        } else {
            account.setPhoneNumber(identifier.value());
        }
        account.setFullName(fullName);
        account.setPasswordHash(passwordEncoder.encode(request.password()));
        account.setAuthProvider(AuthProvider.LOCAL);
        account.setStatus(AccountStatus.ACTIVE);
        account.setTermsAcceptedAt(Instant.now());
        account.setTermsVersion(CURRENT_TERMS_VERSION);
        Account saved = accountRepository.save(account);
        assignSystemRole(saved, AccountRole.PARENT);
        ensureParentProfile(saved);
        otpService.clearRegisterOtp(identifier.value());
        return toAccountResponse(saved);
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        String email = normalizeRequiredEmail(request.email());
        if (!java.util.Objects.equals(request.newPassword(), request.confirmPassword())) {
            throw new AppException(
                    "AUTH_PASSWORD_CONFIRM_MISMATCH",
                    "Password confirmation does not match",
                    HttpStatus.BAD_REQUEST);
        }
        passwordValidator.validate(request.newPassword());

        if (!otpService.hasPendingPasswordReset(email)) {
            throw new AppException("AUTH_OTP_EXPIRED", "OTP expired", HttpStatus.BAD_REQUEST);
        }
        otpService.verifyPasswordResetOtp(email, request.otpCode());

        Account account = accountRepository.findByEmailIgnoreCase(email)
                .orElseThrow(this::invalidPasswordReset);
        if (!canResetPassword(account)) {
            throw invalidPasswordReset();
        }
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new AppException("AUTH_ACCOUNT_INACTIVE", "Account is not active", HttpStatus.FORBIDDEN);
        }

        account.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        accountRepository.save(account);
        otpService.clearPasswordResetOtp(email);
        refreshTokenService.revokeAll(account);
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
        if (!StringUtils.hasText(account.getPasswordHash())) {
            throw badCredentials();
        }
        if (!passwordEncoder.matches(request.password(), account.getPasswordHash())) {
            throw badCredentials();
        }
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new AppException("AUTH_ACCOUNT_INACTIVE", "Account is not active", HttpStatus.FORBIDDEN);
        }
        // Guard: provisioned invitation accounts must set their password via the invitation link first
        if (account.isMustChangePassword()) {
            throw new AppException("AUTH_MUST_ACTIVATE_INVITATION",
                    "Account must be activated via the invitation link before logging in",
                    HttpStatus.FORBIDDEN);
        }

        String accessToken = generateAccessToken(account);
        String refreshToken = refreshTokenService.create(
                account,
                request.deviceId(),
                context.ipAddress(),
                context.userAgent());
        return new AuthTokensResponse(accessToken, refreshToken, "Bearer", jwtTokenProvider.getAccessTtlSeconds());
    }

    @Transactional
    public AuthTokensResponse googleLogin(String googleToken, String deviceId, AuthRequestContext context) {
        java.util.Map<String, Object> claims = googleTokenProvider.verifyAndGetPayload(googleToken);
        Object emailClaim = claims.get("email");
        String email = normalizeOptionalEmail(emailClaim == null ? null : emailClaim.toString());
        if (!StringUtils.hasText(email)) {
            throw new AppException("AUTH_INVALID_TOKEN", "Google token does not contain email", HttpStatus.BAD_REQUEST);
        }
        ensureProviderEmailVerified(claims);

        Account account = accountRepository.findByEmailIgnoreCase(email)
                .map(existing -> {
                    if (existing.getAuthProvider() != AuthProvider.GOOGLE) {
                        throw new AppException("AUTH_PROVIDER_MISMATCH",
                                "Account was registered with a different sign-in provider",
                                HttpStatus.CONFLICT);
                    }
                    return existing;
                })
                .orElseGet(() -> {
                    Account newAccount = new Account();
                    newAccount.setEmail(email);
                    String name = (String) claims.get("name");
                    if (!StringUtils.hasText(name)) {
                        // try to extract from user_metadata if available
                        java.util.Map<?, ?> userMetadata = (java.util.Map<?, ?>) claims.get("user_metadata");
                        if (userMetadata != null && userMetadata.get("full_name") != null) {
                            name = userMetadata.get("full_name").toString();
                        }
                    }
                    newAccount.setFullName(StringUtils.hasText(name) ? name : "VentourKids User");
                    newAccount.setPasswordHash(null);
                    newAccount.setAuthProvider(AuthProvider.GOOGLE);
                    newAccount.setStatus(AccountStatus.ACTIVE);
                    newAccount.setTermsAcceptedAt(Instant.now());
                    newAccount.setTermsVersion(CURRENT_TERMS_VERSION);
                    Account saved = accountRepository.save(newAccount);
                    assignSystemRole(saved, AccountRole.PARENT);
                    return saved;
                });
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new AppException("AUTH_ACCOUNT_INACTIVE", "Account is not active", HttpStatus.FORBIDDEN);
        }
        ensureParentProfileIfParent(account);

        String accessToken = generateAccessToken(account);
        String refreshToken = refreshTokenService.create(
                account,
                deviceId,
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
                authProperties.rateLimit().windowSeconds());
        RefreshTokenService.RotatedRefreshToken rotated = refreshTokenService.rotate(refreshToken);
        if (rotated.account().getStatus() != AccountStatus.ACTIVE) {
            refreshTokenService.revokeAll(rotated.account());
            throw new AppException("AUTH_ACCOUNT_INACTIVE", "Account is not active", HttpStatus.FORBIDDEN);
        }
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
        List<AccountRole> roles = resolveRoles(account.getId());
        UUID schoolId = null;
        String schoolName = null;
        String positionTitle = null;
        if (roles.contains(AccountRole.SCHOOL_REPRESENTATIVE)) {
            UserProfile schoolRep = userProfileRepository
                    .findByAccount_IdAndRoleType(account.getId(), UserProfile.ROLE_SCHOOL_REP)
                    .orElse(null);
            if (schoolRep != null) {
                positionTitle = schoolRep.getPositionTitle();
                if (schoolRep.getSchool() != null) {
                    schoolId = schoolRep.getSchool().getId();
                    schoolName = schoolRep.getSchool().getName();
                }
            }
        }
        return new AuthSessionResponse(
                account.getId(),
                account.getPhoneNumber(),
                account.getEmail(),
                account.getFullName(),
                roles,
                resolvePermissions(account.getId()),
                schoolId,
                schoolName,
                positionTitle);
    }

    /**
     * Generates an access token from the permissions currently stored in the RBAC
     * tables. Permission changes therefore take effect on the next token issue.
     */
    private String generateAccessToken(Account account) {
        List<String> roles = accountRoleAssignmentRepository.findRoleCodesByAccountId(account.getId());
        return jwtTokenProvider.generateAccessToken(account, roles, resolvePermissions(account.getId()));
    }

    private List<String> resolvePermissions(UUID accountId) {
        return accountPermissionRepository.findPermissionCodesByAccountId(accountId);
    }

    private List<AccountRole> resolveRoles(UUID accountId) {
        return accountRoleAssignmentRepository.findRoleCodesByAccountId(accountId).stream()
                .map(code -> {
                    try {
                        return AccountRole.valueOf(code);
                    } catch (IllegalArgumentException e) {
                        return null;
                    }
                })
                .filter(java.util.Objects::nonNull)
                .toList();
    }

    private void assignSystemRole(Account account, AccountRole accountRole) {
        var role = roleRepository.findByCode(accountRole.name())
                .orElseThrow(() -> new AppException("AUTH_ROLE_CONFIG_MISSING", "System role is not configured",
                        HttpStatus.INTERNAL_SERVER_ERROR));
        AccountRoleAssignment assignment = new AccountRoleAssignment();
        assignment.setAccount(account);
        assignment.setRole(role);
        assignment.setId(new AccountRoleId(account.getId(), role.getId()));
        accountRoleAssignmentRepository.save(assignment);
    }

    private void ensureParentProfileIfParent(Account account) {
        if (account.getId() == null) {
            return;
        }
        if (accountRoleAssignmentRepository.findRoleCodesByAccountId(account.getId()).contains(AccountRole.PARENT.name())) {
            ensureParentProfile(account);
        }
    }

    /**
     * Creates a PARENT row in unified {@code user_profiles} when missing.
     */
    private void ensureParentProfile(Account account) {
        if (account.getId() == null
                || userProfileRepository.findByAccount_IdAndRoleType(account.getId(), UserProfile.ROLE_PARENT).isPresent()) {
            return;
        }
        UserProfile profile = new UserProfile();
        profile.setAccount(account);
        profile.setRoleType(UserProfile.ROLE_PARENT);
        profile.setFullName(account.getFullName());
        profile.setContactEmail(account.getEmail());
        profile.setContactPhone(account.getPhoneNumber());
        userProfileRepository.save(profile);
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

    private void ensureIdentifierAvailable(RegistrationIdentifier identifier) {
        if (identifier.type() == LoginIdentifierType.EMAIL) {
            ensureEmailAvailable(identifier.value());
        } else {
            ensurePhoneAvailable(identifier.value());
        }
    }

    private RegistrationIdentifier normalizeRegistrationIdentifier(String identifier) {
        LoginIdentifier normalized = normalizeLoginIdentifier(identifier);
        return new RegistrationIdentifier(normalized.type(), normalized.value());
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

    private String normalizeRequiredEmail(String email) {
        String normalized = normalizeOptionalEmail(email);
        if (!StringUtils.hasText(normalized)) {
            throw new AppException("VALIDATION_FAILED", "Email is required", HttpStatus.BAD_REQUEST);
        }
        return normalized;
    }

    private void ensureProviderEmailVerified(java.util.Map<String, Object> claims) {
        Object emailVerified = claims.get("email_verified");
        if (emailVerified == null) {
            return;
        }
        if (!Boolean.parseBoolean(emailVerified.toString())) {
            throw new AppException(
                    "AUTH_PROVIDER_EMAIL_UNVERIFIED",
                    "Provider email is not verified",
                    HttpStatus.UNAUTHORIZED);
        }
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

    private boolean canResetPassword(Account account) {
        return StringUtils.hasText(account.getEmail());
    }

    private AppException invalidPasswordReset() {
        return new AppException(
                "AUTH_PASSWORD_RESET_INVALID",
                "Password reset request is invalid",
                HttpStatus.BAD_REQUEST);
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
                resolveRoles(account.getId()),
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

    private void validateTermsAccepted(boolean termsAccepted) {
        if (!termsAccepted) {
            throw new AppException(
                    "VALIDATION_FAILED",
                    "Terms and conditions must be accepted",
                    HttpStatus.BAD_REQUEST);
        }
    }

    private record RegistrationIdentifier(LoginIdentifierType type, String value) {
    }
}
