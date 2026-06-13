package com.ktbms.iam.auth;

import com.ktbms.iam.BaseIamTestFixture;
import com.ktbms.iam.domain.entity.Role;
import com.ktbms.iam.domain.entity.User;
import com.ktbms.iam.domain.enums.AccountStatus;
import com.ktbms.iam.domain.policy.PasswordPolicy;
import com.ktbms.iam.dto.request.RegisterRequest;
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
 * IAM-TC-001: Register valid parent account.
 * IAM-TC-002: Register with duplicate email → IAM-001.
 * IAM-TC-003: Register with weak password → IAM-006.
 * IAM-TC-004: Register internal role without invitation → IAM-004.
 */
@DisplayName("RegisterAccountTest – UC-AUTH-01")
class RegisterAccountTest extends BaseIamTestFixture {

    @Mock UserRepository        userRepository;
    @Mock UserSessionRepository sessionRepository;
    @Mock RoleRepository        roleRepository;
    @Mock AuditLogService       auditLogService;

    private PasswordEncoder passwordEncoder;
    private PasswordPolicy  passwordPolicy;
    private AuthService     authService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder(4);
        passwordPolicy  = new PasswordPolicy(8, true, true, true);
        com.ktbms.iam.security.AesEncryptionService aesEncryptionService = new com.ktbms.iam.security.AesEncryptionService("0123456789abcdef0123456789abcdef");
        authService = new AuthService(
            userRepository, sessionRepository, roleRepository,
            passwordEncoder, passwordPolicy, JWT_UTIL, auditLogService, aesEncryptionService
        );
    }

    @Test
    @DisplayName("IAM-TC-001: Valid PARENT registration → 201 with userId and status")
    void tc001_registerValidParent_shouldReturnAuthResponse() throws Exception {
        Role parentRole = makeRole("PARENT");
        when(userRepository.existsByEmailHash(anyString())).thenReturn(false);
        when(userRepository.existsByPhoneHash(anyString())).thenReturn(false);
        when(roleRepository.findByCode("PARENT")).thenReturn(Optional.of(parentRole));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            if (u.getId() == null) {
                java.lang.reflect.Field f = User.class.getDeclaredField("id");
                f.setAccessible(true);
                f.set(u, TEST_USER_ID);
            }
            return u;
        });

        RegisterRequest req = new RegisterRequest(
            TEST_EMAIL, TEST_PHONE, TEST_PASSWORD_RAW,
            TEST_DISPLAY_NAME, "PARENT", null, null, null
        );

        AuthResponse response = authService.register(req);

        assertThat(response).isNotNull();
        assertThat(response.roles()).contains("PARENT");
        assertThat(response.status()).isEqualTo(AccountStatus.PENDING_VERIFICATION.name());
        assertThat(response.accessToken()).isNotBlank();
        verify(auditLogService).log(
            eq(AuditLogService.EVT_ACCOUNT_REGISTERED),
            any(), any(), any(), any(), any()
        );
    }

    @Test
    @DisplayName("IAM-TC-002: Duplicate email → IAM-001 CONFLICT")
    void tc002_duplicateEmail_shouldThrowIamException() {
        when(userRepository.existsByEmailHash(anyString())).thenReturn(true);

        RegisterRequest req = new RegisterRequest(
            TEST_EMAIL, null, TEST_PASSWORD_RAW,
            TEST_DISPLAY_NAME, "PARENT", null, null, null
        );

        assertThatThrownBy(() -> authService.register(req))
            .isInstanceOf(IamException.class)
            .satisfies(ex -> assertThat(((IamException) ex).getErrorCode()).isEqualTo("IAM-001"));
    }

    @Test
    @DisplayName("IAM-TC-003: Weak password → PasswordPolicyViolationException (IAM-006)")
    void tc003_weakPassword_shouldRejectRegistration() {
        when(userRepository.existsByEmailHash(anyString())).thenReturn(false);

        RegisterRequest req = new RegisterRequest(
            TEST_EMAIL, null, "weak",
            TEST_DISPLAY_NAME, "PARENT", null, null, null
        );

        assertThatThrownBy(() -> authService.register(req))
            .isInstanceOf(PasswordPolicy.PasswordPolicyViolationException.class);
    }

    @Test
    @DisplayName("IAM-TC-004: Internal role without invitation token → IAM-004")
    void tc004_internalRoleWithoutInvitation_shouldRejectWithIam004() {
        when(userRepository.existsByEmailHash(anyString())).thenReturn(false);

        RegisterRequest req = new RegisterRequest(
            TEST_EMAIL, null, TEST_PASSWORD_RAW,
            TEST_DISPLAY_NAME, "ADMIN", null, null, null
        );

        assertThatThrownBy(() -> authService.register(req))
            .isInstanceOf(IamException.class)
            .satisfies(ex -> assertThat(((IamException) ex).getErrorCode()).isEqualTo("IAM-004"));
    }
}
