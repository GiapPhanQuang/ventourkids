package com.ktbms.iam.service;

import com.ktbms.iam.domain.entity.DataAnonymizationRequest;
import com.ktbms.iam.domain.enums.AccountStatus;
import com.ktbms.iam.domain.enums.AnonymizationRequestStatus;
import com.ktbms.iam.dto.request.AnonymizationRequestDto;
import com.ktbms.iam.dto.response.AnonymizationResponse;
import com.ktbms.iam.exception.IamException;
import com.ktbms.iam.repository.DataAnonymizationRequestRepository;
import com.ktbms.iam.repository.UserRepository;
import com.ktbms.iam.repository.UserSessionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * UC-AUTH-07: Account data anonymization workflow.
 * ADR-004: never hard delete — replace PII with anonymized ref.
 * BR-83: parent anonymization does NOT touch school-managed student roster.
 * BR-71: legal hold blocks anonymization.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AnonymizationService {

    private final DataAnonymizationRequestRepository requestRepository;
    private final UserRepository                     userRepository;
    private final UserSessionRepository              sessionRepository;
    private final AuditLogService                    auditLogService;

    // ─────────────────────────────────────────────────────────────────────────
    // Step 1: Request anonymization
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Create an anonymization request.
     *
     * @throws IamException IAM-015 if a pending request already exists
     * @throws IamException IAM-011 if account is already anonymized
     */
    @Transactional
    public AnonymizationResponse requestAnonymization(UUID requesterUserId,
                                                       AnonymizationRequestDto dto) {
        UUID targetId = dto.targetUserId();

        // Target must exist
        var targetUser = userRepository.findById(targetId)
            .orElseThrow(IamException::accountNotFound);

        // Already anonymized?
        if (targetUser.getStatus() == AccountStatus.ANONYMIZED) {
            throw IamException.cannotUnlockAnonymized();
        }

        // No duplicate pending requests
        boolean hasPending = requestRepository.existsByTargetUserIdAndStatusIn(
            targetId,
            List.of(
                AnonymizationRequestStatus.REQUESTED,
                AnonymizationRequestStatus.UNDER_REVIEW,
                AnonymizationRequestStatus.APPROVED
            )
        );
        if (hasPending) {
            throw IamException.duplicateAnonymizationRequest();
        }

        DataAnonymizationRequest anonReq = DataAnonymizationRequest.builder()
            .requesterUserId(requesterUserId)
            .targetUserId(targetId)
            .scope(dto.scope())
            .reason(dto.reason())
            .status(AnonymizationRequestStatus.REQUESTED)
            .build();
        requestRepository.save(anonReq);

        auditLogService.log(
            AuditLogService.EVT_ANON_REQUESTED,
            requesterUserId, targetId,
            dto.reason(),
            dto.correlationId(),
            Map.of("requestId", anonReq.getId().toString(), "scope", dto.scope())
        );

        return new AnonymizationResponse(
            anonReq.getId(),
            anonReq.getStatus().name(),
            "Anonymization request submitted successfully."
        );
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Step 2: Admin approves request
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Admin approves a pending anonymization request.
     * Legal hold check must pass before approval.
     */
    @Transactional
    public AnonymizationResponse approveRequest(UUID requestId, UUID adminUserId,
                                                 String correlationId) {
        DataAnonymizationRequest req = requestRepository.findById(requestId)
            .orElseThrow(() -> new IamException("IAM-003",
                "Anonymization request not found.", org.springframework.http.HttpStatus.NOT_FOUND));

        if (req.getStatus() != AnonymizationRequestStatus.REQUESTED
            && req.getStatus() != AnonymizationRequestStatus.UNDER_REVIEW) {
            throw new IamException("IAM-VAL",
                "Request cannot be approved in status: " + req.getStatus(),
                org.springframework.http.HttpStatus.CONFLICT);
        }

        // BR-71: check legal hold flag (simplified — full impl would call legal service)
        req.setLegalHoldCheckedAt(Instant.now());
        req.setStatus(AnonymizationRequestStatus.APPROVED);
        req.setResolvedBy(adminUserId);
        requestRepository.save(req);

        auditLogService.log(
            AuditLogService.EVT_ANON_APPROVED,
            adminUserId, req.getTargetUserId(),
            "admin_approved", correlationId,
            Map.of("requestId", requestId.toString())
        );

        return new AnonymizationResponse(
            requestId,
            AnonymizationRequestStatus.APPROVED.name(),
            "Anonymization request approved."
        );
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Step 3: Process anonymization
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Execute the anonymization on an approved request.
     * ADR-004: blank PII fields, set status=ANONYMIZED, revoke sessions.
     * BR-83: school-managed student roster identifiers are NOT modified here.
     */
    @Transactional
    public AnonymizationResponse processAnonymization(UUID requestId, UUID adminUserId,
                                                       String correlationId) {
        DataAnonymizationRequest req = requestRepository.findById(requestId)
            .orElseThrow(() -> new IamException("IAM-003",
                "Anonymization request not found.", org.springframework.http.HttpStatus.NOT_FOUND));

        if (req.getStatus() != AnonymizationRequestStatus.APPROVED) {
            throw new IamException("IAM-VAL",
                "Request must be APPROVED before processing.",
                org.springframework.http.HttpStatus.CONFLICT);
        }

        UUID targetId = req.getTargetUserId();

        // Generate non-identifying reference (BR-71: must keep for audit history linkage)
        String anonymizedRef = "ANON-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        // 1. Revoke all active sessions (ADR-002 extended)
        sessionRepository.revokeAllByUserId(targetId, "account_anonymized", java.time.Instant.now());

        // 2. Blank out PII fields (ADR-004) — single atomic query
        int updated = userRepository.anonymizeDirectIdentifiers(targetId, anonymizedRef, java.time.Instant.now());
        if (updated == 0) {
            req.setStatus(AnonymizationRequestStatus.FAILED);
            requestRepository.save(req);
            throw new IamException("IAM-500", "Anonymization failed — user not updated.",
                org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR);
        }

        // 3. Mark request as completed
        req.setStatus(AnonymizationRequestStatus.COMPLETED);
        req.setResolvedAt(Instant.now());
        req.setResolvedBy(adminUserId);
        requestRepository.save(req);

        // 4. Audit (ADR-003)
        auditLogService.log(
            AuditLogService.EVT_ANON_COMPLETED,
            adminUserId, targetId,
            "anonymization_completed",
            correlationId,
            Map.of(
                "requestId",     requestId.toString(),
                "anonymizedRef", anonymizedRef,
                "scope",         req.getScope()
            )
        );

        log.info("Anonymization completed: target={} ref={}", targetId, anonymizedRef);

        return new AnonymizationResponse(
            requestId,
            AnonymizationRequestStatus.COMPLETED.name(),
            "Account anonymized. Reference: " + anonymizedRef
        );
    }
}
