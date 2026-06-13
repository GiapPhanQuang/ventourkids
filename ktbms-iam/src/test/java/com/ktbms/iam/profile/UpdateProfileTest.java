package com.ktbms.iam.profile;

import com.ktbms.iam.BaseIamTestFixture;
import com.ktbms.iam.domain.entity.User;
import com.ktbms.iam.domain.enums.AccountStatus;
import com.ktbms.iam.dto.request.UpdateProfileRequest;
import com.ktbms.iam.dto.response.ProfileResponse;
import com.ktbms.iam.exception.IamException;
import com.ktbms.iam.repository.UserRepository;
import com.ktbms.iam.service.AuditLogService;
import com.ktbms.iam.service.ProfileService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;

import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * IAM-TC-016: Update displayName → persisted.
 * IAM-TC-017: Duplicate email → IAM-001.
 */
@DisplayName("UpdateProfileTest – UC-AUTH-06")
class UpdateProfileTest extends BaseIamTestFixture {

    @Mock UserRepository  userRepository;
    @Mock AuditLogService auditLogService;

    private ProfileService profileService;

    @BeforeEach
    void setUp() {
        com.ktbms.iam.security.AesEncryptionService aesEncryptionService = new com.ktbms.iam.security.AesEncryptionService("0123456789abcdef0123456789abcdef");
        profileService = new ProfileService(userRepository, auditLogService, aesEncryptionService);
    }

    @Test
    @DisplayName("IAM-TC-016: Update displayName → persisted and returned")
    void tc016_updateDisplayName_shouldPersistAndReturn() {
        User user = makeUser(AccountStatus.ACTIVE);
        when(userRepository.findById(TEST_USER_ID))
            .thenReturn(Optional.of(user))
            .thenReturn(Optional.of(user));
        when(userRepository.updateAllowedProfileFields(any(), any(), any(), any(), any(), any(), any()))
            .thenReturn(1);

        UpdateProfileRequest req = new UpdateProfileRequest("New Name", null, null);
        profileService.updateOwnProfile(TEST_USER_ID, req);

        verify(userRepository).updateAllowedProfileFields(
            eq(TEST_USER_ID), eq("New Name"),
            isNull(), isNull(), isNull(), isNull(), any()
        );
        verify(auditLogService).log(
            eq(AuditLogService.EVT_PROFILE_UPDATED),
            eq(TEST_USER_ID), eq(TEST_USER_ID), any(), any(),
            argThat(meta -> ((java.util.List<?>) meta.get("updatedFields")).contains("displayName"))
        );
    }

    @Test
    @DisplayName("IAM-TC-017: Email already taken → IAM-001 CONFLICT")
    void tc017_updateWithDuplicateEmail_shouldThrowIam001() {
        User user = makeUser(AccountStatus.ACTIVE);
        when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
        when(userRepository.existsByEmailHash(anyString())).thenReturn(true);

        UpdateProfileRequest req = new UpdateProfileRequest(null, "taken@other.test", null);

        assertThatThrownBy(() -> profileService.updateOwnProfile(TEST_USER_ID, req))
            .isInstanceOf(IamException.class)
            .satisfies(ex -> assertThat(((IamException) ex).getErrorCode()).isEqualTo("IAM-001"));
    }
}
