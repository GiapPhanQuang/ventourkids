package com.ktbms.iam.anonymization;

import com.ktbms.iam.BaseIamTestFixture;
import com.ktbms.iam.domain.entity.DataAnonymizationRequest;
import com.ktbms.iam.domain.enums.AccountStatus;
import com.ktbms.iam.domain.enums.AnonymizationRequestStatus;
import com.ktbms.iam.dto.request.AnonymizationRequestDto;
import com.ktbms.iam.dto.response.AnonymizationResponse;
import com.ktbms.iam.exception.IamException;
import com.ktbms.iam.repository.DataAnonymizationRequestRepository;
import com.ktbms.iam.repository.UserRepository;
import com.ktbms.iam.repository.UserSessionRepository;
import com.ktbms.iam.service.AnonymizationService;
import com.ktbms.iam.service.AuditLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.springframework.http.HttpStatus;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * IAM-TC-018: Submit anonymization request → REQUESTED status.
 */
@DisplayName("AnonymizationRequestTest – UC-AUTH-07 Step 1")
class AnonymizationRequestTest extends BaseIamTestFixture {

    @Mock DataAnonymizationRequestRepository requestRepository;
    @Mock UserRepository        userRepository;
    @Mock UserSessionRepository sessionRepository;
    @Mock AuditLogService       auditLogService;

    private AnonymizationService anonymizationService;

    @BeforeEach
    void setUp() {
        anonymizationService = new AnonymizationService(
            requestRepository, userRepository, sessionRepository, auditLogService);
    }

    @Test
    @DisplayName("IAM-TC-018: Valid request → REQUESTED, audit logged")
    void tc018_validRequest_shouldCreateWithRequestedStatus() throws Exception {
        var targetUser = makeUser(AccountStatus.ACTIVE);
        when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(targetUser));
        when(requestRepository.existsByTargetUserIdAndStatusIn(eq(TEST_USER_ID), anyList()))
            .thenReturn(false);
        when(requestRepository.save(any(DataAnonymizationRequest.class)))
            .thenAnswer(inv -> {
                DataAnonymizationRequest r = inv.getArgument(0);
                java.lang.reflect.Field field = DataAnonymizationRequest.class.getDeclaredField("id");
                field.setAccessible(true);
                field.set(r, UUID.randomUUID());
                return r;
            });

        AnonymizationRequestDto dto = new AnonymizationRequestDto(
            TEST_USER_ID, "OWN_ACCOUNT", "GDPR erasure request", "COR-100");

        AnonymizationResponse response =
            anonymizationService.requestAnonymization(TEST_USER_ID, dto);

        assertThat(response.status()).isEqualTo(AnonymizationRequestStatus.REQUESTED.name());
        assertThat(response.requestId()).isNotNull();
        verify(auditLogService).log(
            eq(AuditLogService.EVT_ANON_REQUESTED),
            eq(TEST_USER_ID), eq(TEST_USER_ID),
            any(), eq("COR-100"), any()
        );
    }

    @Test
    @DisplayName("IAM-TC-018b: Duplicate pending request → IAM-015 CONFLICT")
    void tc018b_duplicatePending_shouldThrowIam015() {
        var targetUser = makeUser(AccountStatus.ACTIVE);
        when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(targetUser));
        when(requestRepository.existsByTargetUserIdAndStatusIn(eq(TEST_USER_ID), anyList()))
            .thenReturn(true);

        AnonymizationRequestDto dto = new AnonymizationRequestDto(
            TEST_USER_ID, "OWN_ACCOUNT", "duplicate", null);

        assertThatThrownBy(() -> anonymizationService.requestAnonymization(TEST_USER_ID, dto))
            .isInstanceOf(IamException.class)
            .satisfies(ex -> {
                IamException iam = (IamException) ex;
                assertThat(iam.getErrorCode()).isEqualTo("IAM-015");
                assertThat(iam.getHttpStatus()).isEqualTo(HttpStatus.CONFLICT);
            });
    }
}
