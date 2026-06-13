package com.ktbms.iam.admin;

import com.ktbms.iam.BaseIamTestFixture;
import com.ktbms.iam.domain.enums.AccountStatus;
import com.ktbms.iam.dto.request.AccountActionRequest;
import com.ktbms.iam.dto.response.AccountActionResponse;
import com.ktbms.iam.exception.IamException;
import com.ktbms.iam.repository.UserRepository;
import com.ktbms.iam.repository.UserSessionRepository;
import com.ktbms.iam.service.AccountAdminService;
import com.ktbms.iam.service.AuditLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.springframework.http.HttpStatus;

import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * IAM-TC-012: Unlock locked account → ACTIVE + audit.
 * IAM-TC-013: Cannot unlock ANONYMIZED account → IAM-011.
 */
@DisplayName("UnlockAccountTest – UC-AUTH-04")
class UnlockAccountTest extends BaseIamTestFixture {

    @Mock UserRepository        userRepository;
    @Mock UserSessionRepository sessionRepository;
    @Mock AuditLogService       auditLogService;

    private AccountAdminService adminService;

    @BeforeEach
    void setUp() {
        adminService = new AccountAdminService(userRepository, sessionRepository, auditLogService);
    }

    @Test
    @DisplayName("IAM-TC-012: Unlock LOCKED account → ACTIVE + audit written")
    void tc012_unlockLockedAccount_shouldRestoreActiveStatus() {
        var lockedUser = makeUser(AccountStatus.LOCKED);
        when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(lockedUser));
        when(userRepository.updateStatus(any(), any(), any())).thenReturn(1);

        AccountActionRequest req = new AccountActionRequest(TEST_USER_ID, "Verified by support", "COR-003");
        AccountActionResponse response = adminService.unlockAccount(TEST_ADMIN_ID, req);

        assertThat(response.status()).isEqualTo(AccountStatus.ACTIVE.name());
        verify(userRepository).updateStatus(eq(TEST_USER_ID), eq(AccountStatus.ACTIVE), any());
        verify(auditLogService).log(
            eq(AuditLogService.EVT_ACCOUNT_UNLOCKED),
            eq(TEST_ADMIN_ID), eq(TEST_USER_ID),
            eq("Verified by support"), eq("COR-003"), any()
        );
    }

    @Test
    @DisplayName("IAM-TC-013: Cannot unlock ANONYMIZED account → IAM-011 CONFLICT (ADR-004)")
    void tc013_unlockAnonymizedAccount_shouldThrowIam011() {
        var anonymizedUser = makeUser(AccountStatus.ANONYMIZED);
        when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(anonymizedUser));

        AccountActionRequest req = new AccountActionRequest(TEST_USER_ID, "Trying to restore", null);

        assertThatThrownBy(() -> adminService.unlockAccount(TEST_ADMIN_ID, req))
            .isInstanceOf(IamException.class)
            .satisfies(ex -> {
                IamException iam = (IamException) ex;
                assertThat(iam.getErrorCode()).isEqualTo("IAM-011");
                assertThat(iam.getHttpStatus()).isEqualTo(HttpStatus.CONFLICT);
            });

        verify(userRepository, never()).updateStatus(any(), any(), any());
    }
}
