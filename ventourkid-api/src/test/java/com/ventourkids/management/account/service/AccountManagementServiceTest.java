package com.ventourkids.management.account.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.dto.AccountResponse;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.AccountRole;
import com.ventourkids.features.identity.entity.AccountRoleAssignment;
import com.ventourkids.features.identity.entity.AccountStatus;
import com.ventourkids.features.identity.entity.Role;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.features.identity.repository.AccountRoleAssignmentRepository;
import com.ventourkids.features.identity.repository.RoleRepository;
import com.ventourkids.features.identity.service.AuditEventService;
import com.ventourkids.features.identity.service.RefreshTokenService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AccountManagementServiceTest {
    private AccountRepository accountRepository;
    private RefreshTokenService refreshTokenService;
    private AuditEventService auditEventService;
    private AccountRoleAssignmentRepository accountRoleAssignmentRepository;
    private RoleRepository roleRepository;
    private AccountManagementService service;

    @BeforeEach
    void setUp() {
        accountRepository = mock(AccountRepository.class);
        refreshTokenService = mock(RefreshTokenService.class);
        auditEventService = mock(AuditEventService.class);
        accountRoleAssignmentRepository = mock(AccountRoleAssignmentRepository.class);
        roleRepository = mock(RoleRepository.class);
        service = new AccountManagementService(accountRepository, refreshTokenService, auditEventService, accountRoleAssignmentRepository, roleRepository);
    }

    @Test
    @SuppressWarnings("unchecked")
    void listAccountsWithPagination() {
        // IAM-ADM-TC-001
        Account acc = account(AccountStatus.ACTIVE);
        Page<Account> page = new PageImpl<>(List.of(acc));
        when(accountRepository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(page);
        when(accountRoleAssignmentRepository.findRoleCodesByAccountId(acc.getId())).thenReturn(List.of("PARENT"));

        Page<AccountResponse> result = service.listAccounts("keyword", AccountStatus.ACTIVE, AccountRole.PARENT, PageRequest.of(0, 10));

        assertEquals(1, result.getTotalElements());
        assertEquals(AccountStatus.ACTIVE, result.getContent().get(0).status());
        assertTrue(result.getContent().get(0).roles().contains(AccountRole.PARENT));
    }

    @Test
    void lockActiveAccountRevokesSessionsAndWritesAudit() {
        // IAM-ADM-TC-003
        UUID actorId = UUID.randomUUID();
        Account target = account(AccountStatus.ACTIVE);
        when(accountRepository.findById(target.getId())).thenReturn(Optional.of(target));
        when(accountRoleAssignmentRepository.findRoleCodesByAccountId(target.getId())).thenReturn(List.of("PARENT"));

        service.lockAccount(actorId, target.getId(), "policy violation");

        assertEquals(AccountStatus.LOCKED, target.getStatus());
        verify(refreshTokenService).revokeAll(target);
        verify(auditEventService).write(actorId, target.getId(), "ACCOUNT_LOCKED", "policy violation");
    }

    @Test
    void rejectAdminActionOnAnonymizedAccount() {
        // IAM-ADM-TC-004
        UUID actorId = UUID.randomUUID();
        Account target = account(AccountStatus.ANONYMIZED);
        when(accountRepository.findById(target.getId())).thenReturn(Optional.of(target));

        AppException ex = assertThrows(AppException.class, () -> service.unlockAccount(actorId, target.getId(), "reviewed"));
        assertEquals("IAM_ACCOUNT_ANONYMIZED", ex.getCode());

        ex = assertThrows(AppException.class, () -> service.lockAccount(actorId, target.getId(), "violation"));
        assertEquals("IAM_ACCOUNT_ANONYMIZED", ex.getCode());

        ex = assertThrows(AppException.class, () -> service.changeRole(actorId, target.getId(), AccountRole.TEACHER));
        assertEquals("IAM_ACCOUNT_ANONYMIZED", ex.getCode());

        verifyNoInteractions(refreshTokenService);
    }

    @Test
    void unlockLockedAccount() {
        // IAM-ADM-TC-005
        UUID actorId = UUID.randomUUID();
        Account target = account(AccountStatus.LOCKED);
        when(accountRepository.findById(target.getId())).thenReturn(Optional.of(target));
        when(accountRoleAssignmentRepository.findRoleCodesByAccountId(target.getId())).thenReturn(List.of("PARENT"));

        service.unlockAccount(actorId, target.getId(), "reviewed");

        assertEquals(AccountStatus.ACTIVE, target.getStatus());
        verify(auditEventService).write(actorId, target.getId(), "ACCOUNT_UNLOCKED", "reviewed");
    }

    @Test
    void changeRoleUpdatesCanonicalRoleRelation() {
        // IAM-ADM-TC-006
        UUID adminId = UUID.randomUUID();
        Account target = account(AccountStatus.ACTIVE);
        Role teacherRole = new Role();
        teacherRole.setId(UUID.randomUUID());
        teacherRole.setCode("TEACHER");

        when(accountRepository.findById(target.getId())).thenReturn(Optional.of(target));
        when(roleRepository.findByCode("TEACHER")).thenReturn(Optional.of(teacherRole));
        when(accountRoleAssignmentRepository.findRoleCodesByAccountId(target.getId())).thenReturn(List.of("TEACHER"));

        service.changeRole(adminId, target.getId(), AccountRole.TEACHER);

        verify(accountRoleAssignmentRepository).deleteByAccount_Id(target.getId());
        ArgumentCaptor<AccountRoleAssignment> captor = ArgumentCaptor.forClass(AccountRoleAssignment.class);
        verify(accountRoleAssignmentRepository).save(captor.capture());
        
        assertEquals(target, captor.getValue().getAccount());
        assertEquals(teacherRole, captor.getValue().getRole());
        verify(auditEventService).write(adminId, target.getId(), "ROLE_CHANGED", "TEACHER");
    }

    @Test
    void accountNotFoundThrowsException() {
        // IAM-ADM-TC-008
        UUID accountId = UUID.randomUUID();
        when(accountRepository.findById(accountId)).thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class, () -> service.lockAccount(UUID.randomUUID(), accountId, "reason"));
        assertEquals("AUTH_ACCOUNT_NOT_FOUND", ex.getCode());
    }

    private Account account(AccountStatus status) {
        Account account = new Account();
        account.setId(UUID.randomUUID());
        account.setPhoneNumber("+84901234567");
        account.setEmail("parent@example.com");
        account.setFullName("Parent User");
        account.setPasswordHash("hash");
        account.setStatus(status);
        return account;
    }
}
