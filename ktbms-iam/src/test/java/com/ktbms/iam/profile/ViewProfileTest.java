package com.ktbms.iam.profile;

import com.ktbms.iam.BaseIamTestFixture;
import com.ktbms.iam.domain.entity.User;
import com.ktbms.iam.domain.enums.AccountStatus;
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
 * IAM-TC-014: View own profile → masked fields.
 * IAM-TC-015: Unknown userId → IAM-003.
 */
@DisplayName("ViewProfileTest – UC-AUTH-05")
class ViewProfileTest extends BaseIamTestFixture {

    @Mock UserRepository  userRepository;
    @Mock AuditLogService auditLogService;

    private ProfileService profileService;

    @BeforeEach
    void setUp() {
        com.ktbms.iam.security.AesEncryptionService aesEncryptionService = new com.ktbms.iam.security.AesEncryptionService("0123456789abcdef0123456789abcdef");
        profileService = new ProfileService(userRepository, auditLogService, aesEncryptionService);
    }

    @Test
    @DisplayName("IAM-TC-014: View own profile → displayName, maskedEmail, roles")
    void tc014_viewOwnProfile_shouldReturnMaskedResponse() {
        User user = makeUser(AccountStatus.ACTIVE);
        when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));

        ProfileResponse response = profileService.getOwnProfile(TEST_USER_ID);

        assertThat(response.userId()).isEqualTo(TEST_USER_ID);
        assertThat(response.displayName()).isEqualTo(TEST_DISPLAY_NAME);
        assertThat(response.emailMasked()).isNotNull();
        assertThat(response.emailMasked()).startsWith("qa");
        assertThat(response.roles()).contains("PARENT");

        verify(auditLogService).log(
            eq(AuditLogService.EVT_PROFILE_VIEWED),
            eq(TEST_USER_ID), eq(TEST_USER_ID), any(), any(), any());
    }

    @Test
    @DisplayName("IAM-TC-015: Non-existent userId → IAM-003 NOT_FOUND")
    void tc015_profileNotFound_shouldThrowIam003() {
        when(userRepository.findById(any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> profileService.getOwnProfile(TEST_USER_ID))
            .isInstanceOf(IamException.class)
            .satisfies(ex -> assertThat(((IamException) ex).getErrorCode()).isEqualTo("IAM-003"));
    }
}
