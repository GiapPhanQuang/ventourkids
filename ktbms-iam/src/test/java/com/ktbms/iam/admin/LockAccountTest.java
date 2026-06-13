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
 * IAM-TC-009: Lock active account → LOCKED, sessions revoked.
 * IAM-TC-010: Audit fields verified.
 * IAM-TC-011: Admin cannot lock own account → IAM-008.
 */
@DisplayName("LockAccountTest – UC-AUTH-03")
class LockAccountTest extends BaseIamTestFixture {

    @Mock UserRepository        userRepository;
    @Mock UserSessionRepository sessionRepository;
    @Mock AuditLogService       auditLogService;

    private AccountAdminService adminService;

    @BeforeEach
    void setUp() {
        adminService = new AccountAdminService(userRepository, sessionRepository, auditLogService);
    }

    @Test
    @DisplayName("IAM-TC-009: Lock active account → LOCKED + sessions revoked")
    void tc009_lockActiveAccount_shouldSucceed() {
        var target = makeUser(AccountStatus.ACTIVE);
        when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(target));
        when(sessionRepository.revokeAllByUserId(eq(TEST_USER_ID), eq("account_locked"), any())).thenReturn(3);
        when(userRepository.updateStatus(eq(TEST_USER_ID), eq(AccountStatus.LOCKED), any())).thenReturn(1);

        AccountActionRequest req = new AccountActionRequest(TEST_USER_ID, "Policy violation", "COR-001");
        AccountActionResponse response = adminService.lockAccount(TEST_ADMIN_ID, req);

        assertThat(response.status()).isEqualTo(AccountStatus.LOCKED.name());
        assertThat(response.message()).contains("3");
        verify(sessionRepository).revokeAllByUserId(eq(TEST_USER_ID), eq("account_locked"), any());
        verify(userRepository).updateStatus(eq(TEST_USER_ID), eq(AccountStatus.LOCKED), any());
    }

    @Test
    @DisplayName("IAM-TC-010: Lock must write audit with actor/reason/metadata")
    void tc010_lockAccount_shouldWriteAuditWithAllFields() {
        var target = makeUser(AccountStatus.ACTIVE);
        when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(target));
        when(sessionRepository.revokeAllByUserId(any(), any(), any())).thenReturn(1);
        when(userRepository.updateStatus(any(), any(), any())).thenReturn(1);

        AccountActionRequest req = new AccountActionRequest(TEST_USER_ID, "Suspicious activity", "COR-002");
        adminService.lockAccount(TEST_ADMIN_ID, req);

        verify(auditLogService).log(
            eq(AuditLogService.EVT_ACCOUNT_LOCKED),
            eq(TEST_ADMIN_ID), eq(TEST_USER_ID),
            eq("Suspicious activity"), eq("COR-002"),
            argThat(meta -> meta.containsKey("revokedSessionCount")
                          && meta.containsKey("previousStatus"))
        );
    }

    @Test
    @DisplayName("IAM-TC-011: Admin cannot lock own account → IAM-008 FORBIDDEN")
    void tc011_adminLockOwnAccount_shouldThrowIam008() {
        AccountActionRequest req = new AccountActionRequest(TEST_ADMIN_ID, "self-lock", null);

        assertThatThrownBy(() -> adminService.lockAccount(TEST_ADMIN_ID, req))
            .isInstanceOf(IamException.class)
            .satisfies(ex -> {
                IamException iam = (IamException) ex;
                assertThat(iam.getErrorCode()).isEqualTo("IAM-008");
                assertThat(iam.getHttpStatus()).isEqualTo(HttpStatus.FORBIDDEN);
            });

        verifyNoInteractions(userRepository, sessionRepository, auditLogService);
    }
}
