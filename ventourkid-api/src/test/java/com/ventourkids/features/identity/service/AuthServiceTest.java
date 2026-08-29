package com.ventourkids.features.identity.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.common.validation.PasswordValidator;
import com.ventourkids.common.validation.PhoneNumberValidator;
import com.ventourkids.features.identity.config.AuthProperties;
import com.ventourkids.features.identity.dto.AuthRequestContext;
import com.ventourkids.features.identity.dto.AuthTokensResponse;
import com.ventourkids.features.identity.dto.AuthSessionResponse;
import com.ventourkids.features.identity.dto.LoginRequest;
import com.ventourkids.features.identity.dto.PasswordResetOtpSendRequest;
import com.ventourkids.features.identity.dto.RegisterOtpSendRequest;
import com.ventourkids.features.identity.dto.RegisterRequest;
import com.ventourkids.features.identity.dto.ResetPasswordRequest;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.AccountRole;
import com.ventourkids.features.identity.entity.AccountStatus;
import com.ventourkids.features.identity.entity.AuthProvider;
import com.ventourkids.features.identity.entity.Role;
import com.ventourkids.features.identity.entity.UserProfile;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.features.identity.repository.AccountPermissionRepository;
import com.ventourkids.features.identity.repository.AccountRoleAssignmentRepository;
import com.ventourkids.features.identity.repository.RoleRepository;
import com.ventourkids.features.identity.repository.UserProfileRepository;
import com.ventourkids.integration.email.EmailClient;
import com.ventourkids.security.jwt.JwtBlacklistService;
import com.ventourkids.security.jwt.JwtTokenProvider;
import com.ventourkids.security.jwt.GoogleTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AuthServiceTest {
    private AccountRepository accountRepository;
    private AccountPermissionRepository accountPermissionRepository;
    private AccountRoleAssignmentRepository accountRoleAssignmentRepository;
    private UserProfileRepository userProfileRepository;
    private RoleRepository roleRepository;
    private PasswordEncoder passwordEncoder;
    private OtpService otpService;
    private EmailClient emailClient;
    private RateLimitService rateLimitService;
    private JwtTokenProvider jwtTokenProvider;
    private RefreshTokenService refreshTokenService;
    private JwtBlacklistService jwtBlacklistService;
    private GoogleTokenProvider googleTokenProvider;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        accountRepository = mock(AccountRepository.class);
        accountPermissionRepository = mock(AccountPermissionRepository.class);
        accountRoleAssignmentRepository = mock(AccountRoleAssignmentRepository.class);
        userProfileRepository = mock(UserProfileRepository.class);
        roleRepository = mock(RoleRepository.class);
        passwordEncoder = mock(PasswordEncoder.class);
        otpService = mock(OtpService.class);
        emailClient = mock(EmailClient.class);
        rateLimitService = mock(RateLimitService.class);
        jwtTokenProvider = mock(JwtTokenProvider.class);
        refreshTokenService = mock(RefreshTokenService.class);
        jwtBlacklistService = mock(JwtBlacklistService.class);
        googleTokenProvider = mock(GoogleTokenProvider.class);

        AuthProperties properties = new AuthProperties(
                new AuthProperties.Otp(300, 60, 5, 6),
                new AuthProperties.RateLimit(60, 5, 10, 30)
        );
        authService = new AuthService(
                accountRepository,
                accountPermissionRepository,
                accountRoleAssignmentRepository,
                userProfileRepository,
                roleRepository,
                new PhoneNumberValidator(),
                new PasswordValidator(),
                passwordEncoder,
                otpService,
                emailClient,
                rateLimitService,
                properties,
                jwtTokenProvider,
                refreshTokenService,
                jwtBlacklistService,
                googleTokenProvider
        );
    }

    @Test
    void sendsRegisterOtpUsingEmail() {
        when(otpService.createRegisterOtp("parent@example.com")).thenReturn("123456");

        authService.sendRegisterOtp(
                new RegisterOtpSendRequest("parent@example.com", null),
                new AuthRequestContext("127.0.0.1", "test")
        );

        verify(otpService).createRegisterOtp("parent@example.com");
        verify(emailClient).sendOtp("parent@example.com", "123456");
    }

    @Test
    void sendsRegisterOtpUsingEmailWhenUserChoosesEmail() {
        when(otpService.createRegisterOtp("parent@example.com")).thenReturn("123456");

        authService.sendRegisterOtp(
                new RegisterOtpSendRequest(" Parent@Example.com ", null),
                new AuthRequestContext("127.0.0.1", "test")
        );

        verify(otpService).createRegisterOtp("parent@example.com");
        verify(emailClient).sendOtp("parent@example.com", "123456");
    }

    @Test
    void sendsPasswordResetOtpForLocalEmailAccount() {
        Account account = activeParent();
        when(accountRepository.findByEmailIgnoreCase("parent@example.com")).thenReturn(Optional.of(account));
        when(otpService.createPasswordResetOtp("parent@example.com")).thenReturn("654321");

        authService.sendPasswordResetOtp(
                new PasswordResetOtpSendRequest(" Parent@Example.com "),
                new AuthRequestContext("127.0.0.1", "test")
        );

        verify(otpService).createPasswordResetOtp("parent@example.com");
        verify(emailClient).sendPasswordResetOtp("parent@example.com", "654321");
    }

    @Test
    void passwordResetOtpRequestDoesNotRevealUnknownEmail() {
        when(accountRepository.findByEmailIgnoreCase("missing@example.com")).thenReturn(Optional.empty());

        authService.sendPasswordResetOtp(
                new PasswordResetOtpSendRequest("missing@example.com"),
                new AuthRequestContext("127.0.0.1", "test")
        );

        verifyNoInteractions(emailClient);
    }

    @Test
    void sendsPasswordResetOtpForGoogleEmailAccount() {
        Account account = activeParent();
        account.setAuthProvider(AuthProvider.GOOGLE);
        account.setPasswordHash(null);
        when(accountRepository.findByEmailIgnoreCase("parent@example.com")).thenReturn(Optional.of(account));
        when(otpService.createPasswordResetOtp("parent@example.com")).thenReturn("654321");

        authService.sendPasswordResetOtp(
                new PasswordResetOtpSendRequest(" Parent@Example.com "),
                new AuthRequestContext("127.0.0.1", "test")
        );

        verify(otpService).createPasswordResetOtp("parent@example.com");
        verify(emailClient).sendPasswordResetOtp("parent@example.com", "654321");
    }

    @Test
    void registersEmailOnlyAccountAfterEmailOtpVerification() {
        Role parentRole = new Role();
        parentRole.setId(UUID.randomUUID());
        parentRole.setCode("PARENT");
        parentRole.setName("Parent");
        when(otpService.hasPendingRegistration("parent@example.com")).thenReturn(true);
        when(passwordEncoder.encode("P@ssw0rd123")).thenReturn("hash");
        when(accountRepository.save(any(Account.class))).thenAnswer(invocation -> {
            Account account = invocation.getArgument(0);
            account.setId(UUID.randomUUID());
            return account;
        });
        when(roleRepository.findByCode("PARENT")).thenReturn(Optional.of(parentRole));
        when(userProfileRepository.findByAccount_IdAndRoleType(any(UUID.class), eq(UserProfile.ROLE_PARENT)))
                .thenReturn(Optional.empty());

        authService.register(new RegisterRequest(
                " Parent@Example.com ",
                "Parent User",
                "P@ssw0rd123",
                "P@ssw0rd123",
                "123456",
                true,
                null));

        var accountCaptor = org.mockito.ArgumentCaptor.forClass(Account.class);
        verify(accountRepository).save(accountCaptor.capture());
        Account saved = accountCaptor.getValue();
        assertEquals("parent@example.com", saved.getEmail());
        assertNull(saved.getPhoneNumber());
        assertNotNull(saved.getTermsAcceptedAt());
        verify(otpService).verifyRegisterOtp("parent@example.com", "123456");
        verify(accountRoleAssignmentRepository).save(any());

        var profileCaptor = org.mockito.ArgumentCaptor.forClass(UserProfile.class);
        verify(userProfileRepository).save(profileCaptor.capture());
        UserProfile profile = profileCaptor.getValue();
        assertEquals(UserProfile.ROLE_PARENT, profile.getRoleType());
        assertEquals("Parent User", profile.getFullName());
        assertEquals("parent@example.com", profile.getContactEmail());
        assertNull(profile.getContactPhone());
        assertEquals(saved.getId(), profile.getAccount().getId());
    }

    @Test
    void registersEmailAccountAfterEmailOtpVerification() {
        Role parentRole = new Role();
        parentRole.setId(UUID.randomUUID());
        parentRole.setCode("PARENT");
        parentRole.setName("Parent");
        when(otpService.hasPendingRegistration("parent@example.com")).thenReturn(true);
        when(passwordEncoder.encode("P@ssw0rd123")).thenReturn("hash");
        when(accountRepository.save(any(Account.class))).thenAnswer(invocation -> {
            Account account = invocation.getArgument(0);
            account.setId(UUID.randomUUID());
            return account;
        });
        when(roleRepository.findByCode("PARENT")).thenReturn(Optional.of(parentRole));
        when(userProfileRepository.findByAccount_IdAndRoleType(any(UUID.class), eq(UserProfile.ROLE_PARENT)))
                .thenReturn(Optional.empty());

        authService.register(new RegisterRequest(
                "parent@example.com",
                "Parent User",
                "P@ssw0rd123",
                "P@ssw0rd123",
                "123456",
                true,
                null));

        var accountCaptor = org.mockito.ArgumentCaptor.forClass(Account.class);
        verify(accountRepository).save(accountCaptor.capture());
        Account saved = accountCaptor.getValue();
        assertNull(saved.getPhoneNumber());
        assertEquals("parent@example.com", saved.getEmail());
        verify(otpService).verifyRegisterOtp("parent@example.com", "123456");

        var profileCaptor = org.mockito.ArgumentCaptor.forClass(UserProfile.class);
        verify(userProfileRepository).save(profileCaptor.capture());
        UserProfile profile = profileCaptor.getValue();
        assertEquals(UserProfile.ROLE_PARENT, profile.getRoleType());
        assertEquals("Parent User", profile.getFullName());
        assertNull(profile.getContactPhone());
        assertEquals("parent@example.com", profile.getContactEmail());
    }

    @Test
    void rejectsRegistrationWhenPasswordConfirmationDoesNotMatch() {
        AppException exception = assertThrows(
                AppException.class,
                () -> authService.register(new RegisterRequest(
                        "parent@example.com",
                        "Parent User",
                        "P@ssw0rd123",
                        "Different@123",
                        "123456",
                        true,
                        null)));

        assertEquals("AUTH_PASSWORD_CONFIRM_MISMATCH", exception.getCode());
        verifyNoInteractions(otpService);
        verify(accountRepository, never()).save(any(Account.class));
    }

    @Test
    void logsInWithNormalizedEmail() {
        Account account = activeParent();
        when(accountRepository.findByEmailIgnoreCase("parent@example.com")).thenReturn(Optional.of(account));
        stubSuccessfulLogin(account);

        AuthTokensResponse response = authService.login(
                new LoginRequest(" Parent@Example.com ", "P@ssw0rd123", "mobile"),
                new AuthRequestContext("127.0.0.1", "test")
        );

        assertEquals("access-token", response.accessToken());
        verify(accountRepository).findByEmailIgnoreCase("parent@example.com");
    }

    @Test
    void logsInWithNormalizedVietnamPhoneNumber() {
        Account account = activeParent();
        when(accountRepository.findByPhoneNumber("+84901234567")).thenReturn(Optional.of(account));
        stubSuccessfulLogin(account);

        AuthTokensResponse response = authService.login(
                new LoginRequest("090 123 4567", "P@ssw0rd123", "mobile"),
                new AuthRequestContext("127.0.0.1", "test")
        );

        assertEquals("access-token", response.accessToken());
        verify(accountRepository).findByPhoneNumber("+84901234567");
    }

    @Test
    void rejectsInvalidLoginIdentifier() {
        AppException exception = assertThrows(AppException.class, () -> authService.login(
                new LoginRequest("abc", "P@ssw0rd123", "mobile"),
                new AuthRequestContext("127.0.0.1", "test")));

        assertEquals("AUTH_PHONE_INVALID", exception.getCode());
        verify(accountRepository, never()).findByEmailIgnoreCase(any());
        verify(accountRepository, never()).findByPhoneNumber(any());
    }

    @Test
    void resetsPasswordAfterEmailOtpVerification() {
        Account account = activeParent();
        when(otpService.hasPendingPasswordReset("parent@example.com")).thenReturn(true);
        when(accountRepository.findByEmailIgnoreCase("parent@example.com")).thenReturn(Optional.of(account));
        when(passwordEncoder.encode("NewP@ss123")).thenReturn("new-hash");

        authService.resetPassword(new ResetPasswordRequest(
                " Parent@Example.com ",
                "654321",
                "NewP@ss123",
                "NewP@ss123"
        ));

        assertEquals("new-hash", account.getPasswordHash());
        verify(otpService).verifyPasswordResetOtp("parent@example.com", "654321");
        verify(accountRepository).save(account);
        verify(otpService).clearPasswordResetOtp("parent@example.com");
        verify(refreshTokenService).revokeAll(account);
    }

    @Test
    void resetPasswordAddsLocalPasswordForGoogleEmailAccount() {
        Account account = activeParent();
        account.setAuthProvider(AuthProvider.GOOGLE);
        account.setPasswordHash(null);
        when(otpService.hasPendingPasswordReset("parent@example.com")).thenReturn(true);
        when(accountRepository.findByEmailIgnoreCase("parent@example.com")).thenReturn(Optional.of(account));
        when(passwordEncoder.encode("NewP@ss123")).thenReturn("new-hash");

        authService.resetPassword(new ResetPasswordRequest(
                " Parent@Example.com ",
                "654321",
                "NewP@ss123",
                "NewP@ss123"
        ));

        assertEquals("new-hash", account.getPasswordHash());
        assertEquals(AuthProvider.GOOGLE, account.getAuthProvider());
        verify(accountRepository).save(account);
        verify(refreshTokenService).revokeAll(account);
    }

    @Test
    void logsInWithPasswordHashForGoogleAccountAfterPasswordReset() {
        Account account = activeParent();
        account.setAuthProvider(AuthProvider.GOOGLE);
        when(accountRepository.findByEmailIgnoreCase("parent@example.com")).thenReturn(Optional.of(account));
        stubSuccessfulLogin(account);

        AuthTokensResponse response = authService.login(
                new LoginRequest(" Parent@Example.com ", "P@ssw0rd123", "mobile"),
                new AuthRequestContext("127.0.0.1", "test")
        );

        assertEquals("access-token", response.accessToken());
        verify(accountRepository).findByEmailIgnoreCase("parent@example.com");
    }

    @Test
    void resetPasswordRejectsMismatchedConfirmation() {
        AppException exception = assertThrows(AppException.class, () -> authService.resetPassword(
                new ResetPasswordRequest(
                        "parent@example.com",
                        "654321",
                        "NewP@ss123",
                        "Different@123"
                )));

        assertEquals("AUTH_PASSWORD_CONFIRM_MISMATCH", exception.getCode());
    }

    @Test
    void returnsServerSidePermissionsForCurrentSession() {
        Account account = activeParent();
        when(accountRepository.findById(account.getId())).thenReturn(Optional.of(account));
        when(accountPermissionRepository.findPermissionCodesByAccountId(account.getId()))
                .thenReturn(List.of("TOUR_VIEW"));
        when(accountRoleAssignmentRepository.findRoleCodesByAccountId(account.getId()))
                .thenReturn(List.of("PARENT"));

        AuthSessionResponse response = authService.getSession(account.getId());

        assertEquals(account.getId(), response.accountId());
        assertEquals(List.of(AccountRole.PARENT), response.roles());
        assertEquals(List.of("TOUR_VIEW"), response.permissions());
    }

    @Test
    void getSessionRejectsLockedAccount() {
        Account account = activeParent();
        account.setStatus(AccountStatus.LOCKED);
        when(accountRepository.findById(account.getId())).thenReturn(Optional.of(account));

        AppException exception = assertThrows(
                AppException.class,
                () -> authService.getSession(account.getId()));

        assertEquals("AUTH_ACCOUNT_INACTIVE", exception.getCode());
        verify(accountPermissionRepository, never()).findPermissionCodesByAccountId(any(UUID.class));
        verify(accountRoleAssignmentRepository, never()).findRoleCodesByAccountId(any(UUID.class));
    }

    @Test
    void refreshRotatesRefreshTokenIssuesClaimsFromLiveGrantsAndBlacklistsOldAccessToken() {
        Account account = activeParent();
        when(refreshTokenService.rotate("refresh-token"))
                .thenReturn(new RefreshTokenService.RotatedRefreshToken(account, "rotated-refresh-token"));
        when(accountRoleAssignmentRepository.findRoleCodesByAccountId(account.getId()))
                .thenReturn(List.of("PARENT"));
        when(accountPermissionRepository.findPermissionCodesByAccountId(account.getId()))
                .thenReturn(List.of("TOUR_VIEW", "MEDIA_VIEW"));
        when(jwtTokenProvider.generateAccessToken(
                eq(account),
                eq(List.of("PARENT")),
                eq(List.of("TOUR_VIEW", "MEDIA_VIEW"))))
                .thenReturn("new-access-token");
        when(jwtTokenProvider.extractJti("old-access-token")).thenReturn(Optional.of("old-jti"));
        when(jwtTokenProvider.getAccessTtlSeconds()).thenReturn(900L);

        AuthTokensResponse response = authService.refresh(
                "refresh-token",
                "old-access-token",
                new AuthRequestContext("192.0.2.10", "JUnit"));

        assertEquals("new-access-token", response.accessToken());
        assertEquals("rotated-refresh-token", response.refreshToken());
        verify(jwtBlacklistService).blacklist("old-jti", 900L);
    }

    @Test
    void refreshRejectsLockedAccountAndRevokesAllRefreshSessions() {
        Account account = activeParent();
        account.setStatus(AccountStatus.LOCKED);
        when(refreshTokenService.rotate("refresh-token"))
                .thenReturn(new RefreshTokenService.RotatedRefreshToken(account, "rotated-refresh-token"));

        AppException exception = assertThrows(
                AppException.class,
                () -> authService.refresh(
                        "refresh-token",
                        "old-access-token",
                        new AuthRequestContext("192.0.2.10", "JUnit")));

        assertEquals("AUTH_ACCOUNT_INACTIVE", exception.getCode());
        verify(refreshTokenService).revokeAll(account);
        verify(jwtTokenProvider, never()).generateAccessToken(any(), any(), any());
        verify(jwtBlacklistService, never()).blacklist(any(), anyLong());
    }

    @Test
    void logoutBlacklistsAccessTokenAndRevokesRefreshToken() {
        when(jwtTokenProvider.extractJti("access-token")).thenReturn(Optional.of("access-jti"));
        when(jwtTokenProvider.getAccessTtlSeconds()).thenReturn(900L);

        authService.logout("access-token", "refresh-token");

        verify(jwtBlacklistService).blacklist("access-jti", 900L);
        verify(refreshTokenService).revoke("refresh-token");
    }

    @Test
    void googleLoginCreatesParentProfileForNewParentAccount() {
        Role parentRole = new Role();
        parentRole.setId(UUID.randomUUID());
        parentRole.setCode("PARENT");
        parentRole.setName("Parent");
        when(googleTokenProvider.verifyAndGetPayload("google-token")).thenReturn(Map.of(
                "email", " Parent@Example.com ",
                "email_verified", true,
                "name", "Parent User"
        ));
        when(accountRepository.findByEmailIgnoreCase("parent@example.com")).thenReturn(Optional.empty());
        when(accountRepository.save(any(Account.class))).thenAnswer(invocation -> {
            Account account = invocation.getArgument(0);
            account.setId(UUID.randomUUID());
            return account;
        });
        when(roleRepository.findByCode("PARENT")).thenReturn(Optional.of(parentRole));
        when(userProfileRepository.findByAccount_IdAndRoleType(any(UUID.class), eq(UserProfile.ROLE_PARENT)))
                .thenReturn(Optional.empty());
        when(accountPermissionRepository.findPermissionCodesByAccountId(any(UUID.class))).thenReturn(List.of("TOUR_VIEW"));
        when(accountRoleAssignmentRepository.findRoleCodesByAccountId(any(UUID.class))).thenReturn(List.of("PARENT"));
        when(jwtTokenProvider.generateAccessToken(any(Account.class), eq(List.of("PARENT")), eq(List.of("TOUR_VIEW"))))
                .thenReturn("access-token");
        when(jwtTokenProvider.getAccessTtlSeconds()).thenReturn(900L);
        when(refreshTokenService.create(any(Account.class), eq("mobile"), eq("127.0.0.1"), eq("test")))
                .thenReturn("refresh-token");

        AuthTokensResponse response = authService.googleLogin(
                "google-token",
                "mobile",
                new AuthRequestContext("127.0.0.1", "test")
        );

        assertEquals("access-token", response.accessToken());
        var profileCaptor = org.mockito.ArgumentCaptor.forClass(UserProfile.class);
        verify(userProfileRepository).save(profileCaptor.capture());
        UserProfile profile = profileCaptor.getValue();
        assertEquals(UserProfile.ROLE_PARENT, profile.getRoleType());
        assertEquals("Parent User", profile.getFullName());
        assertEquals("parent@example.com", profile.getContactEmail());
        assertEquals(AuthProvider.GOOGLE, profile.getAccount().getAuthProvider());
    }

    @Test
    void rejectsRoleEscalationBeforeOtpOrPersistence() {
        AppException exception = assertThrows(
                AppException.class,
                () -> authService.register(new RegisterRequest(
                        "parent@example.com",
                        "Parent User",
                        "P@ssw0rd123",
                        "P@ssw0rd123",
                        "123456",
                        true,
                        "ADMIN")));

        assertEquals("AUTH_ROLE_NOT_ALLOWED", exception.getCode());
        verifyNoInteractions(otpService);
        verify(accountRepository, never()).save(any(Account.class));
        verify(accountRoleAssignmentRepository, never()).save(any());
    }

    @Test
    void usesSameBadCredentialsErrorWhenAccountDoesNotExist() {
        when(accountRepository.findByEmailIgnoreCase("missing@example.com")).thenReturn(Optional.empty());

        AppException exception = assertThrows(
                AppException.class,
                () -> authService.login(
                        new LoginRequest("missing@example.com", "Wrong@123", "web"),
                        new AuthRequestContext("192.0.2.10", "JUnit")));

        assertEquals("AUTH_BAD_CREDENTIALS", exception.getCode());
        verify(refreshTokenService, never()).create(any(), any(), any(), any());
    }

    @Test
    void rejectsInactiveAccountWithoutIssuingTokens() {
        Account account = activeParent();
        account.setStatus(AccountStatus.SUSPENDED);
        when(accountRepository.findByEmailIgnoreCase("parent@example.com")).thenReturn(Optional.of(account));
        when(passwordEncoder.matches("P@ssw0rd123", account.getPasswordHash())).thenReturn(true);

        AppException exception = assertThrows(
                AppException.class,
                () -> authService.login(
                        new LoginRequest("parent@example.com", "P@ssw0rd123", "web"),
                        new AuthRequestContext("192.0.2.10", "JUnit")));

        assertEquals("AUTH_ACCOUNT_INACTIVE", exception.getCode());
        verify(jwtTokenProvider, never()).generateAccessToken(any(), any(), any());
        verify(refreshTokenService, never()).create(any(), any(), any(), any());
    }

    @Test
    void rejectsGoogleLoginWhenEmailBelongsToLocalProvider() {
        Account localAccount = activeParent();
        localAccount.setAuthProvider(AuthProvider.LOCAL);
        when(googleTokenProvider.verifyAndGetPayload("google-token")).thenReturn(Map.of(
                "email", "parent@example.com",
                "email_verified", true));
        when(accountRepository.findByEmailIgnoreCase("parent@example.com")).thenReturn(Optional.of(localAccount));

        AppException exception = assertThrows(
                AppException.class,
                () -> authService.googleLogin(
                        "google-token",
                        "web",
                        new AuthRequestContext("192.0.2.10", "JUnit")));

        assertEquals("AUTH_PROVIDER_MISMATCH", exception.getCode());
        verify(accountRepository, never()).save(any(Account.class));
        verify(refreshTokenService, never()).create(any(), any(), any(), any());
    }

    @Test
    void rejectsGoogleLoginWithUnverifiedProviderEmail() {
        when(googleTokenProvider.verifyAndGetPayload("google-token")).thenReturn(Map.of(
                "email", "parent@example.com",
                "email_verified", false));

        AppException exception = assertThrows(
                AppException.class,
                () -> authService.googleLogin(
                        "google-token",
                        "web",
                        new AuthRequestContext("192.0.2.10", "JUnit")));

        assertEquals("AUTH_PROVIDER_EMAIL_UNVERIFIED", exception.getCode());
        verifyNoInteractions(accountRepository);
        verify(refreshTokenService, never()).create(any(), any(), any(), any());
    }

    private void stubSuccessfulLogin(Account account) {
        when(passwordEncoder.matches("P@ssw0rd123", account.getPasswordHash())).thenReturn(true);
        when(accountPermissionRepository.findPermissionCodesByAccountId(account.getId()))
                .thenReturn(List.of("TOUR_VIEW"));
        when(accountRoleAssignmentRepository.findRoleCodesByAccountId(account.getId()))
                .thenReturn(List.of("PARENT"));
        when(jwtTokenProvider.generateAccessToken(eq(account), eq(List.of("PARENT")), eq(List.of("TOUR_VIEW")))).thenReturn("access-token");
        when(jwtTokenProvider.getAccessTtlSeconds()).thenReturn(900L);
        when(refreshTokenService.create(account, "mobile", "127.0.0.1", "test"))
                .thenReturn("refresh-token");
    }

    private Account activeParent() {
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
