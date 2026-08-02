package com.ventourkids.features.identity.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.common.validation.PhoneNumberValidator;
import com.ventourkids.features.identity.dto.AccountResponse;
import com.ventourkids.features.identity.dto.ProfileUpdateRequest;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.features.identity.repository.AccountRoleAssignmentRepository;
import com.ventourkids.features.identity.repository.ParentProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link ProfileService} — mã TC: PROF (xem KTBMS-IAM-TDD-001 §S3).
 */
class ProfileServiceTest {

    private static final UUID ACCOUNT_ID = UUID.randomUUID();

    private AccountRepository accountRepository;
    private AuditEventService auditEventService;
    private AccountRoleAssignmentRepository accountRoleAssignmentRepository;
    private PhoneNumberValidator phoneNumberValidator;
    private ParentProfileRepository parentProfileRepository;
    private ProfileService profileService;

    @BeforeEach
    void setUp() {
        accountRepository = mock(AccountRepository.class);
        auditEventService = mock(AuditEventService.class);
        accountRoleAssignmentRepository = mock(AccountRoleAssignmentRepository.class);
        phoneNumberValidator = mock(PhoneNumberValidator.class);
        parentProfileRepository = mock(ParentProfileRepository.class);
        profileService = new ProfileService(
                accountRepository, auditEventService, accountRoleAssignmentRepository,
                phoneNumberValidator, parentProfileRepository);
    }

    private Account existingAccount() {
        Account account = new Account();
        account.setFullName("Old Name");
        account.setEmail("old@example.test");
        account.setPhoneNumber("+84900000001");
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));
        return account;
    }

    @Test
        // PROF-TC-001 — getOwnProfile account không tồn tại → AUTH_ACCOUNT_NOT_FOUND
    void getOwnProfileThrowsWhenAccountMissing() {
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class,
                () -> profileService.getOwnProfile(ACCOUNT_ID));

        assertEquals("AUTH_ACCOUNT_NOT_FOUND", ex.getCode());
    }

    @Test
        // PROF-TC-002 — fullName rỗng → VALIDATION_FAILED
    void updateRejectsBlankFullName() {
        existingAccount();
        ProfileUpdateRequest req = new ProfileUpdateRequest("   ", null, null);

        AppException ex = assertThrows(AppException.class,
                () -> profileService.updateOwnProfile(ACCOUNT_ID, req));

        assertEquals("VALIDATION_FAILED", ex.getCode());
    }

    @Test
        // PROF-TC-003 (biên) — fullName > 120 ký tự → VALIDATION_FAILED
    void updateRejectsTooLongFullName() {
        existingAccount();
        ProfileUpdateRequest req = new ProfileUpdateRequest("a".repeat(121), null, null);

        AppException ex = assertThrows(AppException.class,
                () -> profileService.updateOwnProfile(ACCOUNT_ID, req));

        assertEquals("VALIDATION_FAILED", ex.getCode());
    }

    @Test
        // PROF-TC-004 — email sai định dạng → VALIDATION_FAILED
    void updateRejectsInvalidEmail() {
        existingAccount();
        ProfileUpdateRequest req = new ProfileUpdateRequest(null, "not-an-email", null);

        AppException ex = assertThrows(AppException.class,
                () -> profileService.updateOwnProfile(ACCOUNT_ID, req));

        assertEquals("VALIDATION_FAILED", ex.getCode());
    }

    @Test
        // PROF-TC-005 — email đã tồn tại ở account khác → AUTH_EMAIL_EXISTS
    void updateRejectsDuplicateEmail() {
        existingAccount();
        when(accountRepository.existsByEmailIgnoreCase("new@example.test")).thenReturn(true);
        ProfileUpdateRequest req = new ProfileUpdateRequest(null, "new@example.test", null);

        AppException ex = assertThrows(AppException.class,
                () -> profileService.updateOwnProfile(ACCOUNT_ID, req));

        assertEquals("AUTH_EMAIL_EXISTS", ex.getCode());
    }

    @Test
        // PROF-TC-006 — phone đã tồn tại ở account khác → AUTH_PHONE_EXISTS
    void updateRejectsDuplicatePhone() {
        existingAccount();
        when(phoneNumberValidator.requireE164("+84900000002")).thenReturn("+84900000002");
        when(accountRepository.existsByPhoneNumber("+84900000002")).thenReturn(true);
        ProfileUpdateRequest req = new ProfileUpdateRequest(null, null, "+84900000002");

        AppException ex = assertThrows(AppException.class,
                () -> profileService.updateOwnProfile(ACCOUNT_ID, req));

        assertEquals("AUTH_PHONE_EXISTS", ex.getCode());
    }

    @Test
        // PROF-TC-007 — cập nhật fullName hợp lệ → lưu + ghi audit
    void updateSucceedsAndWritesAudit() {
        Account account = existingAccount();
        when(accountRoleAssignmentRepository.findRoleCodesByAccountId(any())).thenReturn(List.of());
        ProfileUpdateRequest req = new ProfileUpdateRequest("New Name", null, null);

        AccountResponse response = profileService.updateOwnProfile(ACCOUNT_ID, req);

        assertEquals("New Name", account.getFullName());
        assertEquals("New Name", response.fullName());
        verify(auditEventService).write(ACCOUNT_ID, ACCOUNT_ID, "PROFILE_UPDATED", "Own profile updated");
        verify(parentProfileRepository, never()).save(any());
    }
}
