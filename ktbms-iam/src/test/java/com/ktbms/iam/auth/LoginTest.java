package com.ktbms.iam.auth;

import com.ktbms.iam.BaseIamTestFixture;
import com.ktbms.iam.domain.entity.User;
import com.ktbms.iam.domain.entity.UserSession;
import com.ktbms.iam.domain.enums.AccountStatus;
import com.ktbms.iam.domain.policy.PasswordPolicy;
import com.ktbms.iam.dto.request.LoginRequest;
import com.ktbms.iam.dto.response.AuthResponse;
import com.ktbms.iam.exception.IamException;
import com.ktbms.iam.repository.RoleRepository;
import com.ktbms.iam.repository.UserRepository;
import com.ktbms.iam.repository.UserSessionRepository;
import com.ktbms.iam.service.AuditLogService;
import com.ktbms.iam.service.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * IAM-TC-006: Successful login returns JWT.
 * IAM-TC-007: Wrong password → IAM-002.
 */
@DisplayName("LoginTest – UC-AUTH-02")
class LoginTest extends BaseIamTestFixture {

    @Mock UserRepository        userRepository;
    @Mock UserSessionRepository sessionRepository;
    @Mock RoleRepository        roleRepository;
    @Mock AuditLogService       auditLogService;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
        PasswordPolicy passwordPolicy = new PasswordPolicy(8, true, true, true);
        com.ktbms.iam.security.AesEncryptionService aesEncryptionService = new com.ktbms.iam.security.AesEncryptionService("0123456789abcdef0123456789abcdef");
        authService = new AuthService(
            userRepository, sessionRepository, roleRepository,
            passwordEncoder, passwordPolicy, JWT_UTIL, auditLogService, aesEncryptionService
        );
    }

    @Test
    @DisplayName("IAM-TC-006: Valid credentials → AuthResponse with JWT + refresh token")
    void tc006_validCredentials_shouldReturnTokens() {
        User activeUser = makeUser(AccountStatus.ACTIVE);
        when(userRepository.findByEmailHash(anyString())).thenReturn(Optional.of(activeUser));
        when(sessionRepository.save(any(UserSession.class)))
            .thenAnswer(inv -> {
                UserSession s = inv.getArgument(0);
                try {
                    java.lang.reflect.Field f = UserSession.class.getDeclaredField("id");
                    f.setAccessible(true);
                    f.set(s, java.util.UUID.randomUUID());
                } catch (Exception e) { /* ignore */ }
                return s;
            });

        LoginRequest req = new LoginRequest(
            TEST_EMAIL, TEST_PASSWORD_RAW, null, null, "test-device", "127.0.0.1"
        );

        AuthResponse response = authService.login(req);

        assertThat(response).isNotNull();
        assertThat(response.accessToken()).isNotBlank();
        assertThat(response.refreshToken()).isNotBlank();
        assertThat(response.userId()).isEqualTo(TEST_USER_ID);
        assertThat(response.roles()).contains("PARENT");
        verify(auditLogService).log(
            eq(AuditLogService.EVT_LOGIN_SUCCESS), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("IAM-TC-007: Wrong password → IAM-002 UNAUTHORIZED (MSG05)")
    void tc007_wrongPassword_shouldThrowInvalidCredentials() {
        User activeUser = makeUser(AccountStatus.ACTIVE);
        when(userRepository.findByEmailHash(anyString())).thenReturn(Optional.of(activeUser));

        LoginRequest req = new LoginRequest(
            TEST_EMAIL, "WrongPass@999", null, null, null, null
        );

        assertThatThrownBy(() -> authService.login(req))
            .isInstanceOf(IamException.class)
            .satisfies(ex -> assertThat(((IamException) ex).getErrorCode()).isEqualTo("IAM-002"));

        verify(auditLogService).log(
            eq(AuditLogService.EVT_LOGIN_FAILED),
            isNull(), eq(TEST_USER_ID), eq("bad_credentials"), any(), any());
    }
}
