package com.ktbms.iam.anonymization;

import com.ktbms.iam.BaseIamTestFixture;
import com.ktbms.iam.domain.entity.DataAnonymizationRequest;
import com.ktbms.iam.domain.enums.AccountStatus;
import com.ktbms.iam.domain.enums.AnonymizationRequestStatus;
import com.ktbms.iam.dto.request.AccountActionRequest;
import com.ktbms.iam.dto.response.AnonymizationResponse;
import com.ktbms.iam.exception.IamException;
import com.ktbms.iam.repository.DataAnonymizationRequestRepository;
import com.ktbms.iam.repository.UserRepository;
import com.ktbms.iam.repository.UserSessionRepository;
import com.ktbms.iam.service.AccountAdminService;
import com.ktbms.iam.service.AnonymizationService;
import com.ktbms.iam.service.AuditLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * IAM-TC-019: Process approved request → PII blanked, COMPLETED.
 * IAM-TC-020: ANONYMIZED is terminal, relocking fails with IAM-011.
 */
@DisplayName("AnonymizationProcessorTest – UC-AUTH-07 Steps 2 & 3")
class AnonymizationProcessorTest extends BaseIamTestFixture {

    @Mock DataAnonymizationRequestRepository requestRepository;
    @Mock UserRepository        userRepository;
    @Mock UserSessionRepository sessionRepository;
    @Mock AuditLogService       auditLogService;

    private AnonymizationService anonymizationService;
    private UUID requestId;
    private DataAnonymizationRequest approvedRequest;

    @BeforeEach
    void setUp() {
        anonymizationService = new AnonymizationService(
            requestRepository, userRepository, sessionRepository, auditLogService);

        requestId = UUID.randomUUID();
        approvedRequest = DataAnonymizationRequest.builder()
            .id(requestId)
            .requesterUserId(TEST_USER_ID)
            .targetUserId(TEST_USER_ID)
            .scope("OWN_ACCOUNT")
            .reason("GDPR")
            .status(AnonymizationRequestStatus.APPROVED)
            .build();
    }

    @Test
    @DisplayName("IAM-TC-019: Process APPROVED request → PII blanked, sessions revoked, COMPLETED")
    void tc019_processApprovedRequest_shouldAnonymizeUser() {
        when(requestRepository.findById(requestId)).thenReturn(Optional.of(approvedRequest));
        when(sessionRepository.revokeAllByUserId(eq(TEST_USER_ID), eq("account_anonymized"), any())).thenReturn(2);
        when(userRepository.anonymizeDirectIdentifiers(eq(TEST_USER_ID), anyString(), any())).thenReturn(1);
        when(requestRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        AnonymizationResponse response =
            anonymizationService.processAnonymization(requestId, TEST_ADMIN_ID, "COR-200");

        assertThat(response.status()).isEqualTo(AnonymizationRequestStatus.COMPLETED.name());
        assertThat(response.message()).contains("ANON-");

        verify(userRepository).anonymizeDirectIdentifiers(eq(TEST_USER_ID), anyString(), any());
        verify(sessionRepository).revokeAllByUserId(eq(TEST_USER_ID), eq("account_anonymized"), any());
        verify(auditLogService).log(
            eq(AuditLogService.EVT_ANON_COMPLETED),
            eq(TEST_ADMIN_ID), eq(TEST_USER_ID),
            any(), eq("COR-200"), any()
        );
    }

    @Test
    @DisplayName("IAM-TC-020: ANONYMIZED status is terminal — relocking fails with IAM-011")
    void tc020_anonymizedStatus_isTerminalCannotRelock() {
        var anonymizedUser = makeUser(AccountStatus.ANONYMIZED);
        when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(anonymizedUser));

        AccountAdminService adminService =
            new AccountAdminService(userRepository, sessionRepository, auditLogService);

        AccountActionRequest lockReq =
            new AccountActionRequest(TEST_USER_ID, "lock attempt", null);

        assertThatThrownBy(() -> adminService.lockAccount(TEST_ADMIN_ID, lockReq))
            .isInstanceOf(IamException.class)
            .satisfies(ex -> assertThat(((IamException) ex).getErrorCode()).isEqualTo("IAM-011"));

        verify(userRepository, never()).updateStatus(any(), any(), any());
    }
}
