package com.ventourkids.features.identity.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.common.validation.PasswordValidator;
import com.ventourkids.common.validation.PhoneNumberValidator;
import com.ventourkids.features.identity.config.AuthProperties;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthServiceTest {
    private AccountRepository accountRepository;
    private PasswordEncoder passwordEncoder;
    private OtpService otpService;
    private EmailClient emailClient;
    private RateLimitService rateLimitService;
    private JwtTokenProvider jwtTokenProvider;
    private RefreshTokenService refreshTokenService;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        accountRepository = mock(AccountRepository.class);
        passwordEncoder = mock(PasswordEncoder.class);
        otpService = mock(OtpService.class);
        emailClient = mock(EmailClient.class);
        rateLimitService = mock(RateLimitService.class);
        jwtTokenProvider = mock(JwtTokenProvider.class);
        refreshTokenService = mock(RefreshTokenService.class);

        authService = new AuthService(
                accountRepository,
                new PhoneNumberValidator(),
                new PasswordValidator(),
                passwordEncoder,
                otpService,
                emailClient,
                rateLimitService,
                new AuthProperties(
                        new AuthProperties.Otp(300, 60, 5, 6),
                        new AuthProperties.RateLimit(60, 5, 10, 30)
                ),
                jwtTokenProvider,
                refreshTokenService,
                mock(JwtBlacklistService.class)
        );
    }

    @Test
    void sendRegisterOtpUsesEmailAndMailClient() {
        when(otpService.createRegisterOtp("parent@example.com")).thenReturn("123456");

        authService.sendRegisterOtp(
                new RegisterOtpSendRequest(" Parent@Example.com ", null),
                new AuthRequestContext("127.0.0.1", "JUnit")
        );

        verify(otpService).createRegisterOtp("parent@example.com");
        verify(emailClient).sendOtp("parent@example.com", "123456");
    }

    @Test
    void publicRegisterOtpRejectsClientSuppliedRole() {
        AppException exception = assertThrows(
                AppException.class,
                () -> authService.sendRegisterOtp(
                        new RegisterOtpSendRequest("0901234567", "ADMIN"),
                        new AuthRequestContext("127.0.0.1", "JUnit")
                )
        );

        assertEquals("AUTH_ROLE_NOT_ALLOWED", exception.getCode());
        verify(otpService, never()).createRegisterOtp(anyString());
    }

    @Test
    void registerRejectsPasswordThatDoesNotMeetPolicy() {
        AppException exception = assertThrows(
                AppException.class,
                () -> authService.register(new RegisterRequest(
                        "+84901234567",
                        "Parent User",
                        "parent@example.com",
                        "password",
                        "123456",
                        true,
                        null
                ))
        );

        assertEquals("VALIDATION_FAILED", exception.getCode());
        verify(accountRepository, never()).save(any(Account.class));
    }

    @Test
    void registerRejectsMissingTermsAcceptance() {
        AppException exception = assertThrows(
                AppException.class,
                () -> authService.register(new RegisterRequest(
                        "+84901234567",
                        "Parent User",
                        "parent@example.com",
                        "P@ssw0rd123",
                        "123456",
                        false,
                        null
                ))
        );

        assertEquals("VALIDATION_FAILED", exception.getCode());
        verify(accountRepository, never()).save(any(Account.class));
    }

    @Test
    void registerStoresTermsAcceptance() {
        when(otpService.hasPendingRegistration("parent@example.com")).thenReturn(true);
        when(passwordEncoder.encode("P@ssw0rd123")).thenReturn("hash");
        when(accountRepository.save(any(Account.class))).thenAnswer(invocation -> {
            Account account = invocation.getArgument(0);
            account.setId(UUID.randomUUID());
            return account;
        });

        authService.register(new RegisterRequest(
                "+84901234567",
                "Parent User",
                "Parent@Example.com",
                "P@ssw0rd123",
                "123456",
                true,
                null
        ));

        verify(accountRepository).save(argThat(account -> {
            assertNotNull(account.getTermsAcceptedAt());
            assertEquals("2026-06-22-v1", account.getTermsVersion());
            return true;
        }));
    }

    @Test
    void loginAcceptsNormalizedEmailIdentifier() {
        Account account = activeAccount();
        when(accountRepository.findByEmailIgnoreCase("parent@example.com")).thenReturn(Optional.of(account));
        when(passwordEncoder.matches("P@ssw0rd123", account.getPasswordHash())).thenReturn(true);
        when(jwtTokenProvider.generateAccessToken(account)).thenReturn("access-token");
        when(jwtTokenProvider.getAccessTtlSeconds()).thenReturn(900L);
        when(refreshTokenService.create(account, "web", "127.0.0.1", "JUnit"))
                .thenReturn("refresh-token");

        AuthTokensResponse response = authService.login(
                new LoginRequest(" Parent@Example.com ", "P@ssw0rd123", "web"),
                new AuthRequestContext("127.0.0.1", "JUnit")
        );

        assertEquals("access-token", response.accessToken());
        assertEquals("refresh-token", response.refreshToken());
        verify(accountRepository).findByEmailIgnoreCase("parent@example.com");
    }

    private Account activeAccount() {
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
