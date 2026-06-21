package com.ventourkids.features.identity.service;

import com.ventourkids.common.validation.PasswordValidator;
import com.ventourkids.common.validation.PhoneNumberValidator;
import com.ventourkids.features.identity.config.AuthProperties;
import com.ventourkids.features.identity.dto.AuthRequestContext;
import com.ventourkids.features.identity.dto.AuthTokensResponse;
import com.ventourkids.features.identity.dto.AuthSessionResponse;
import com.ventourkids.features.identity.dto.LoginRequest;
import com.ventourkids.features.identity.dto.RegisterOtpSendRequest;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.AccountRole;
import com.ventourkids.features.identity.entity.AccountStatus;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.features.identity.repository.AccountPermissionRepository;
import com.ventourkids.features.identity.repository.AccountRoleAssignmentRepository;
import com.ventourkids.features.identity.repository.RoleRepository;
import com.ventourkids.integration.sms.SmsClient;
import com.ventourkids.security.jwt.JwtBlacklistService;
import com.ventourkids.security.jwt.JwtTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthServiceTest {
    private AccountRepository accountRepository;
    private AccountPermissionRepository accountPermissionRepository;
    private PasswordEncoder passwordEncoder;
    private OtpService otpService;
    private SmsClient smsClient;
    private RateLimitService rateLimitService;
    private JwtTokenProvider jwtTokenProvider;
    private RefreshTokenService refreshTokenService;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        accountRepository = mock(AccountRepository.class);
        accountPermissionRepository = mock(AccountPermissionRepository.class);
        passwordEncoder = mock(PasswordEncoder.class);
        otpService = mock(OtpService.class);
        smsClient = mock(SmsClient.class);
        rateLimitService = mock(RateLimitService.class);
        jwtTokenProvider = mock(JwtTokenProvider.class);
        refreshTokenService = mock(RefreshTokenService.class);

        AuthProperties properties = new AuthProperties(
                new AuthProperties.Otp(300, 60, 5, 6),
                new AuthProperties.RateLimit(60, 5, 10, 30)
        );
        authService = new AuthService(
                accountRepository,
                accountPermissionRepository,
                mock(AccountRoleAssignmentRepository.class),
                mock(RoleRepository.class),
                new PhoneNumberValidator(),
                new PasswordValidator(),
                passwordEncoder,
                otpService,
                smsClient,
                rateLimitService,
                properties,
                jwtTokenProvider,
                refreshTokenService,
                mock(JwtBlacklistService.class)
        );
    }

    @Test
    void sendsRegisterOtpUsingPhoneNumberOnly() {
        when(otpService.createRegisterOtp("+84901234567")).thenReturn("123456");

        authService.sendRegisterOtp(
                new RegisterOtpSendRequest("0901234567", null),
                new AuthRequestContext("127.0.0.1", "test")
        );

        verify(otpService).createRegisterOtp("+84901234567");
        verify(smsClient).sendOtp("+84901234567", "123456");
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
    void logsInWithNormalizedPhoneNumber() {
        Account account = activeParent();
        when(accountRepository.findByPhoneNumber("+84901234567")).thenReturn(Optional.of(account));
        stubSuccessfulLogin(account);

        authService.login(
                new LoginRequest("0901234567", "P@ssw0rd123", "mobile"),
                new AuthRequestContext("127.0.0.1", "test")
        );

        verify(accountRepository).findByPhoneNumber("+84901234567");
    }

    @Test
    void returnsServerSidePermissionsForCurrentSession() {
        Account account = activeParent();
        when(accountRepository.findById(account.getId())).thenReturn(Optional.of(account));
        when(accountPermissionRepository.findPermissionCodesByAccountId(account.getId()))
                .thenReturn(List.of("TOUR_VIEW"));

        AuthSessionResponse response = authService.getSession(account.getId());

        assertEquals(account.getId(), response.accountId());
        assertEquals(List.of("TOUR_VIEW"), response.permissions());
    }

    private void stubSuccessfulLogin(Account account) {
        when(passwordEncoder.matches("P@ssw0rd123", account.getPasswordHash())).thenReturn(true);
        when(accountPermissionRepository.findPermissionCodesByAccountId(account.getId()))
                .thenReturn(List.of("TOUR_VIEW"));
        when(jwtTokenProvider.generateAccessToken(account, List.of("TOUR_VIEW"))).thenReturn("access-token");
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
        account.setRole(AccountRole.PARENT);
        account.setStatus(AccountStatus.ACTIVE);
        return account;
    }
}
