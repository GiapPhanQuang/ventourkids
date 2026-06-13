package com.ktbms.iam.auth;

import com.ktbms.iam.BaseIamTestFixture;
import com.ktbms.iam.domain.enums.AccountStatus;
import com.ktbms.iam.domain.policy.PasswordPolicy;
import com.ktbms.iam.dto.request.LoginRequest;
import com.ktbms.iam.exception.IamException;
import com.ktbms.iam.repository.RoleRepository;
import com.ktbms.iam.repository.UserRepository;
import com.ktbms.iam.repository.UserSessionRepository;
import com.ktbms.iam.service.AuditLogService;
import com.ktbms.iam.service.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * IAM-TC-008: All four blocked statuses must deny login with 403 (BR-14, ADR-002).
 */
@DisplayName("AccountStatusTest – BR-14 blocked statuses")
class AccountStatusTest extends BaseIamTestFixture {

    @Mock UserRepository        userRepository;
    @Mock UserSessionRepository sessionRepository;
    @Mock RoleRepository        roleRepository;
    @Mock AuditLogService       auditLogService;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        com.ktbms.iam.security.AesEncryptionService aesEncryptionService = new com.ktbms.iam.security.AesEncryptionService("0123456789abcdef0123456789abcdef");
        authService = new AuthService(
            userRepository, sessionRepository, roleRepository,
            new BCryptPasswordEncoder(4),
            new PasswordPolicy(8, true, true, true),
            JWT_UTIL, auditLogService, aesEncryptionService
        );
    }

    @ParameterizedTest(name = "Status={0} → IAM-014")
    @EnumSource(value = AccountStatus.class,
        names = {"LOCKED", "SUSPENDED", "DEACTIVATED", "ANONYMIZED"})
    @DisplayName("IAM-TC-008: Any blocked status must deny login")
    void tc008_blockedStatus_shouldDenyLogin(AccountStatus blockedStatus) {
        var blockedUser = makeUser(blockedStatus);
        when(userRepository.findByEmailHash(anyString())).thenReturn(Optional.of(blockedUser));

        LoginRequest req = new LoginRequest(
            TEST_EMAIL, TEST_PASSWORD_RAW, null, null, null, null);

        assertThatThrownBy(() -> authService.login(req))
            .isInstanceOf(IamException.class)
            .satisfies(ex -> {
                IamException iam = (IamException) ex;
                assertThat(iam.getErrorCode()).isEqualTo("IAM-014");
                assertThat(iam.getHttpStatus()).isEqualTo(HttpStatus.FORBIDDEN);
            });

        verify(auditLogService).log(
            eq(AuditLogService.EVT_LOGIN_FAILED),
            isNull(), eq(TEST_USER_ID),
            eq("blocked_status"), any(), any()
        );
    }
}
