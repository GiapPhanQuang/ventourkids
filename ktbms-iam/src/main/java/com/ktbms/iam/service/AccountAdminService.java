package com.ktbms.iam.service;

import com.ktbms.iam.domain.enums.AccountStatus;
import com.ktbms.iam.domain.policy.AccountStatusPolicy;
import com.ktbms.iam.dto.request.AccountActionRequest;
import com.ktbms.iam.dto.response.AccountActionResponse;
import com.ktbms.iam.exception.IamException;
import com.ktbms.iam.repository.UserRepository;
import com.ktbms.iam.repository.UserSessionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

/**
 * Admin account control: lock (UC-AUTH-03) and unlock (UC-AUTH-04).
 * ADR-003: status change + session revoke + audit in ONE transaction.
 * BR-15: admin cannot lock own account.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AccountAdminService {

    private final UserRepository        userRepository;
    private final UserSessionRepository sessionRepository;
    private final AuditLogService       auditLogService;

    // ─────────────────────────────────────────────────────────────────────────
    // UC-AUTH-03  Lock Account
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Lock a user account.
     *
     * @param adminUserId the authenticated admin performing the action
     * @param req         lock request (targetUserId + reason)
     * @throws IamException IAM-008 if admin tries to lock own account
     * @throws IamException IAM-009 if account is already locked
     * @throws IamException IAM-003 if target not found
     */
    @Transactional
    public AccountActionResponse lockAccount(UUID adminUserId, AccountActionRequest req) {
        UUID targetId = req.targetUserId();

        // BR-15: admin cannot lock their own account
        if (adminUserId.equals(targetId)) {
            throw IamException.cannotLockOwnAccount();
        }

        var user = userRepository.findById(targetId)
            .orElseThrow(IamException::accountNotFound);

        // Already locked?
        if (user.getStatus() == AccountStatus.LOCKED) {
            throw IamException.alreadyLocked();
        }

        // Anonymized accounts cannot transition back
        if (AccountStatusPolicy.isTerminal(user.getStatus())) {
            throw IamException.cannotUnlockAnonymized();
        }

        AccountStatus previousStatus = user.getStatus();

        // 1. Revoke all active sessions (ADR-002)
        int revokedCount = sessionRepository.revokeAllByUserId(targetId, "account_locked", java.time.Instant.now());

        // 2. Update status
        userRepository.updateStatus(targetId, AccountStatus.LOCKED, java.time.Instant.now());

        // 3. Audit in same transaction (ADR-003)
        auditLogService.log(
            AuditLogService.EVT_ACCOUNT_LOCKED,
            adminUserId, targetId,
            req.reason(),
            req.correlationId(),
            Map.of(
                "previousStatus",      previousStatus.name(),
                "revokedSessionCount", revokedCount
            )
        );

        return new AccountActionResponse(
            targetId,
            AccountStatus.LOCKED.name(),
            "Account locked. " + revokedCount + " active session(s) revoked."
        );
    }

    // ─────────────────────────────────────────────────────────────────────────
    // UC-AUTH-04  Unlock Account
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Unlock a locked account.
     *
     * @throws IamException IAM-011 if account is anonymized (terminal state)
     * @throws IamException IAM-003 if target not found
     */
    @Transactional
    public AccountActionResponse unlockAccount(UUID adminUserId, AccountActionRequest req) {
        UUID targetId = req.targetUserId();

        var user = userRepository.findById(targetId)
            .orElseThrow(IamException::accountNotFound);

        // ADR-004: anonymized accounts are terminal — cannot be reactivated
        if (AccountStatusPolicy.isTerminal(user.getStatus())) {
            throw IamException.cannotUnlockAnonymized();
        }

        if (!AccountStatusPolicy.canUnlock(user.getStatus())) {
            throw new IamException("IAM-VAL",
                "Account is not in a locked state. Current status: " + user.getStatus(),
                org.springframework.http.HttpStatus.CONFLICT);
        }

        // Restore to ACTIVE
        userRepository.updateStatus(targetId, AccountStatus.ACTIVE, java.time.Instant.now());

        // Audit (ADR-003)
        auditLogService.log(
            AuditLogService.EVT_ACCOUNT_UNLOCKED,
            adminUserId, targetId,
            req.reason(),
            req.correlationId(),
            Map.of("restoredStatus", AccountStatus.ACTIVE.name())
        );

        return new AccountActionResponse(
            targetId,
            AccountStatus.ACTIVE.name(),
            "Account unlocked successfully."
        );
    }
}
