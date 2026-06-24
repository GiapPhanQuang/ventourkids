package com.ventourkids.features.identity.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.AccountStatus;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.features.identity.repository.AccountRoleAssignmentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AccountManagementServiceTest {
    private AccountRepository accountRepository;
    private RefreshTokenService refreshTokenService;
    private AuditEventService auditEventService;
    private AccountRoleAssignmentRepository accountRoleAssignmentRepository;
    private AccountManagementService service;

    @BeforeEach
    void setUp() {
        accountRepository = mock(AccountRepository.class);
        refreshTokenService = mock(RefreshTokenService.class);
        auditEventService = mock(AuditEventService.class);
        accountRoleAssignmentRepository = mock(AccountRoleAssignmentRepository.class);
        service = new AccountManagementService(accountRepository, refreshTokenService, auditEventService, accountRoleAssignmentRepository);
    }

    @Test
    void lockAccountRequiresReasonRevokesSessionsAndWritesAudit() {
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
    void unlockRejectsAnonymizedAccount() {
        UUID actorId = UUID.randomUUID();
        Account target = account(AccountStatus.ANONYMIZED);
        when(accountRepository.findById(target.getId())).thenReturn(Optional.of(target));

        AppException exception = assertThrows(
                AppException.class,
                () -> service.unlockAccount(actorId, target.getId(), "reviewed")
        );

        assertEquals("IAM_ACCOUNT_ANONYMIZED", exception.getCode());
        verifyNoInteractions(refreshTokenService);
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
