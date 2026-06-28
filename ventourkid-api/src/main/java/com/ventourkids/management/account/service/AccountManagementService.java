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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class AccountManagementService {
    private final AccountRepository accountRepository;
    private final RefreshTokenService refreshTokenService;
    private final AuditEventService auditEventService;
    private final AccountRoleAssignmentRepository accountRoleAssignmentRepository;
    private final RoleRepository roleRepository;

    public AccountManagementService(AccountRepository accountRepository,
                                    RefreshTokenService refreshTokenService,
                                    AuditEventService auditEventService,
                                    AccountRoleAssignmentRepository accountRoleAssignmentRepository,
                                    RoleRepository roleRepository) {
        this.accountRepository = accountRepository;
        this.refreshTokenService = refreshTokenService;
        this.auditEventService = auditEventService;
        this.accountRoleAssignmentRepository = accountRoleAssignmentRepository;
        this.roleRepository = roleRepository;
    }

    @Transactional(readOnly = true)
    public Page<AccountResponse> listAccounts(String keyword, AccountStatus status, AccountRole role, Pageable pageable) {
        Specification<Account> spec = (root, query, cb) -> cb.conjunction();
        if (keyword != null && !keyword.isBlank()) {
            spec = spec.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("email")), "%" + keyword.toLowerCase() + "%"),
                    cb.like(cb.lower(root.get("fullName")), "%" + keyword.toLowerCase() + "%"),
                    cb.like(root.get("phoneNumber"), "%" + keyword + "%")
            ));
        }
        if (status != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        if (role != null) {
            spec = spec.and((root, query, cb) -> {
                if (query == null) return cb.conjunction();
                var subquery = query.subquery(UUID.class);
                var subRoot = subquery.from(AccountRoleAssignment.class);
                subquery.select(subRoot.get("account").get("id"))
                        .where(cb.equal(subRoot.get("role").get("code"), role.name()));
                return root.get("id").in(subquery);
            });
        }

        return accountRepository.findAll(spec, pageable).map(account -> {
            List<String> roleCodes = accountRoleAssignmentRepository.findRoleCodesByAccountId(account.getId());
            List<AccountRole> roles = roleCodes.stream()
                    .map(code -> {
                        try {
                            return AccountRole.valueOf(code);
                        } catch (IllegalArgumentException e) {
                            return null;
                        }
                    })
                    .filter(r -> r != null)
                    .collect(Collectors.toList());
            return new AccountResponse(account.getId(), account.getPhoneNumber(), account.getEmail(),
                    account.getFullName(), roles, account.getStatus());
        });
    }

    @Transactional
    public AccountResponse lockAccount(UUID adminId, UUID targetAccountId, String reason) {
        Account target = accountRepository.findById(targetAccountId)
                .orElseThrow(() -> new AppException("AUTH_ACCOUNT_NOT_FOUND", "Account not found", HttpStatus.NOT_FOUND));

        if (target.getStatus() == AccountStatus.ANONYMIZED) {
            throw new AppException("IAM_ACCOUNT_ANONYMIZED", "Cannot modify anonymized account", HttpStatus.FORBIDDEN);
        }

        target.setStatus(AccountStatus.LOCKED);
        accountRepository.save(target);

        refreshTokenService.revokeAll(target);
        auditEventService.write(adminId, targetAccountId, "ACCOUNT_LOCKED", reason);
        return toResponse(target);
    }

    @Transactional
    public AccountResponse unlockAccount(UUID adminId, UUID targetAccountId, String reason) {
        Account target = accountRepository.findById(targetAccountId)
                .orElseThrow(() -> new AppException("AUTH_ACCOUNT_NOT_FOUND", "Account not found", HttpStatus.NOT_FOUND));

        if (target.getStatus() == AccountStatus.ANONYMIZED) {
            throw new AppException("IAM_ACCOUNT_ANONYMIZED", "Cannot modify anonymized account", HttpStatus.FORBIDDEN);
        }

        target.setStatus(AccountStatus.ACTIVE);
        accountRepository.save(target);

        auditEventService.write(adminId, targetAccountId, "ACCOUNT_UNLOCKED", reason);
        return toResponse(target);
    }

    @Transactional
    public AccountResponse changeRole(UUID adminId, UUID targetAccountId, AccountRole newRole) {
        Account target = accountRepository.findById(targetAccountId)
                .orElseThrow(() -> new AppException("AUTH_ACCOUNT_NOT_FOUND", "Account not found", HttpStatus.NOT_FOUND));

        if (target.getStatus() == AccountStatus.ANONYMIZED) {
            throw new AppException("IAM_ACCOUNT_ANONYMIZED", "Cannot modify anonymized account", HttpStatus.FORBIDDEN);
        }

        Role roleEntity = roleRepository.findByCode(newRole.name())
                .orElseThrow(() -> new AppException("IAM_ROLE_INVALID", "Invalid role specified", HttpStatus.BAD_REQUEST));

        accountRoleAssignmentRepository.deleteByAccount_Id(targetAccountId);

        AccountRoleAssignment newAssignment = new AccountRoleAssignment();
        newAssignment.setAccount(target);
        newAssignment.setRole(roleEntity);
        accountRoleAssignmentRepository.save(newAssignment);

        auditEventService.write(adminId, targetAccountId, "ROLE_CHANGED", newRole.name());
        return toResponse(target);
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
