package com.ventourkids.features.identity.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.common.validation.PhoneNumberValidator;
import com.ventourkids.features.identity.dto.ProfileUpdateRequest;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.AccountRole;
import com.ventourkids.features.identity.entity.AccountStatus;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.features.identity.repository.AccountRoleAssignmentRepository;
import com.ventourkids.features.identity.repository.ParentProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProfileServiceTest {
    private AccountRepository accountRepository;
    private AuditEventService auditEventService;
    private AccountRoleAssignmentRepository accountRoleAssignmentRepository;
    private PhoneNumberValidator phoneNumberValidator;
    private ParentProfileRepository parentProfileRepository;
    private ProfileService profileService;

    private UUID accountId;
    private Account account;

    @BeforeEach
    void setUp() {
        accountRepository = mock(AccountRepository.class);
        auditEventService = mock(AuditEventService.class);
        accountRoleAssignmentRepository = mock(AccountRoleAssignmentRepository.class);
        phoneNumberValidator = mock(PhoneNumberValidator.class);
        parentProfileRepository = mock(ParentProfileRepository.class);

        profileService = new ProfileService(
                accountRepository,
                auditEventService,
                accountRoleAssignmentRepository,
                phoneNumberValidator,
                parentProfileRepository);

        accountId = UUID.randomUUID();
        account = new Account();
        account.setId(accountId);
        account.setFullName("Nguyen Van A");
        account.setEmail("a@example.com");
        account.setPhoneNumber("+84901234567");
        account.setStatus(AccountStatus.ACTIVE);

        when(accountRepository.findById(accountId)).thenReturn(Optional.of(account));
        when(accountRoleAssignmentRepository.findRoleCodesByAccountId(accountId))
                .thenReturn(List.of(AccountRole.SALES_STAFF.name()));
        when(phoneNumberValidator.requireE164(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void updateOwnProfile_parentChangingPhoneIsRejected() {
        when(accountRoleAssignmentRepository.findRoleCodesByAccountId(accountId))
                .thenReturn(List.of(AccountRole.PARENT.name()));

        AppException error = assertThrows(AppException.class, () -> profileService.updateOwnProfile(
                accountId,
                new ProfileUpdateRequest(null, null, "+84909999999")));

        assertEquals("PROFILE_PARENT_PHONE_LOCKED", error.getCode());
        assertEquals(HttpStatus.FORBIDDEN, error.getStatus());
        verify(auditEventService, never()).write(any(), any(), any(), any());
    }

    @Test
    void updateOwnProfile_parentCanUpdateFullNameAndEmail() {
        when(accountRoleAssignmentRepository.findRoleCodesByAccountId(accountId))
                .thenReturn(List.of(AccountRole.PARENT.name()));
        when(parentProfileRepository.findByAccount_Id(accountId)).thenReturn(Optional.empty());

        var response = profileService.updateOwnProfile(
                accountId,
                new ProfileUpdateRequest("Phu Huynh Moi", "parent@example.com", null));

        assertEquals("Phu Huynh Moi", response.fullName());
        assertEquals("parent@example.com", response.email());
        assertEquals("+84901234567", response.phoneNumber());
        verify(auditEventService).write(eq(accountId), eq(accountId), eq("PROFILE_UPDATED"), any());
    }

    @Test
    void updateOwnProfile_salesStaffCanChangePhone() {
        when(accountRepository.existsByPhoneNumber("+84909999999")).thenReturn(false);

        var response = profileService.updateOwnProfile(
                accountId,
                new ProfileUpdateRequest("Sales Updated", null, "+84909999999"));

        assertEquals("Sales Updated", response.fullName());
        assertEquals("+84909999999", response.phoneNumber());
        verify(auditEventService).write(eq(accountId), eq(accountId), eq("PROFILE_UPDATED"), any());
    }

    @Test
    void updateOwnProfile_parentSamePhoneIsNoOp() {
        when(accountRoleAssignmentRepository.findRoleCodesByAccountId(accountId))
                .thenReturn(List.of(AccountRole.PARENT.name()));

        var response = profileService.updateOwnProfile(
                accountId,
                new ProfileUpdateRequest(null, null, "+84901234567"));

        assertEquals("+84901234567", response.phoneNumber());
        verify(auditEventService, never()).write(any(), any(), any(), any());
    }
}
