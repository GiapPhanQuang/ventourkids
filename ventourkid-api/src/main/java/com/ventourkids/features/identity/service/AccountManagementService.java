package com.ventourkids.features.identity.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.dto.AccountResponse;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.AccountRole;
import com.ventourkids.features.identity.entity.AccountStatus;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.features.identity.repository.AccountRoleAssignmentRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.UUID;

@Service
public class AccountManagementService {
    private final AccountRepository accountRepository;
    private final RefreshTokenService refreshTokenService;
    private final AuditEventService auditEventService;
    private final AccountRoleAssignmentRepository accountRoleAssignmentRepository;

    public AccountManagementService(
            AccountRepository accountRepository,
            RefreshTokenService refreshTokenService,
            AuditEventService auditEventService,
            AccountRoleAssignmentRepository accountRoleAssignmentRepository
    ) {
        this.accountRepository = accountRepository;
        this.refreshTokenService = refreshTokenService;
        this.auditEventService = auditEventService;
        this.accountRoleAssignmentRepository = accountRoleAssignmentRepository;
    }

    @Transactional
    public AccountResponse lockAccount(UUID actorAccountId, UUID targetAccountId, String reason) {
        String normalizedReason = requireReason(reason);
        Account target = requireAccount(targetAccountId);
        if (target.getStatus() == AccountStatus.ANONYMIZED) {
            throw new AppException("IAM_ACCOUNT_ANONYMIZED", "Anonymized account cannot be locked", HttpStatus.CONFLICT);
        }

        target.setStatus(AccountStatus.LOCKED);
        refreshTokenService.revokeAll(target);
        auditEventService.write(actorAccountId, targetAccountId, "ACCOUNT_LOCKED", normalizedReason);
        return toResponse(target);
    }

    @Transactional
    public AccountResponse unlockAccount(UUID actorAccountId, UUID targetAccountId, String reason) {
        String normalizedReason = requireReason(reason);
        Account target = requireAccount(targetAccountId);
        if (target.getStatus() == AccountStatus.ANONYMIZED) {
            throw new AppException("IAM_ACCOUNT_ANONYMIZED", "Anonymized account cannot be unlocked", HttpStatus.CONFLICT);
        }

        target.setStatus(AccountStatus.ACTIVE);
        auditEventService.write(actorAccountId, targetAccountId, "ACCOUNT_UNLOCKED", normalizedReason);
        return toResponse(target);
    }

    private Account requireAccount(UUID accountId) {
        return accountRepository.findById(accountId)
                .orElseThrow(() -> new AppException("AUTH_ACCOUNT_NOT_FOUND", "Account not found", HttpStatus.NOT_FOUND));
    }

    private String requireReason(String reason) {
        String value = reason == null ? "" : reason.trim();
        if (!StringUtils.hasText(value)) {
            throw new AppException("VALIDATION_FAILED", "Reason is required", HttpStatus.BAD_REQUEST);
        }
        if (value.length() > 500) {
            throw new AppException("VALIDATION_FAILED", "Reason must be at most 500 characters", HttpStatus.BAD_REQUEST);
        }
        return value;
    }

    private AccountResponse toResponse(Account account) {
        return new AccountResponse(
                account.getId(),
                account.getPhoneNumber(),
                account.getEmail(),
                account.getFullName(),
                resolveRoles(account.getId()),
                account.getStatus()
        );
    }

    private List<AccountRole> resolveRoles(UUID accountId) {
        return accountRoleAssignmentRepository.findRoleCodesByAccountId(accountId).stream()
                .map(code -> {
                    try {
                        return AccountRole.valueOf(code);
                    } catch (IllegalArgumentException e) {
                        return null;
                    }
                })
                .filter(java.util.Objects::nonNull)
                .toList();
    }
}
