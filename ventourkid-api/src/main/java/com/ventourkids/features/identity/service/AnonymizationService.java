package com.ventourkids.features.identity.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.dto.AnonymizationRequestResponse;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.AccountStatus;
import com.ventourkids.features.identity.entity.AnonymizationRequestStatus;
import com.ventourkids.features.identity.entity.DataAnonymizationRequest;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.features.identity.repository.DataAnonymizationRequestRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class AnonymizationService {
    private final AccountRepository accountRepository;
    private final DataAnonymizationRequestRepository requestRepository;
    private final RefreshTokenService refreshTokenService;
    private final AuditEventService auditEventService;

    public AnonymizationService(
            AccountRepository accountRepository,
            DataAnonymizationRequestRepository requestRepository,
            RefreshTokenService refreshTokenService,
            AuditEventService auditEventService
    ) {
        this.accountRepository = accountRepository;
        this.requestRepository = requestRepository;
        this.refreshTokenService = refreshTokenService;
        this.auditEventService = auditEventService;
    }

    @Transactional
    public AnonymizationRequestResponse requestOwnAnonymization(UUID requesterAccountId, String reason) {
        Account requester = requireAccount(requesterAccountId);
        DataAnonymizationRequest request = new DataAnonymizationRequest();
        request.setRequester(requester);
        request.setTarget(requester);
        request.setReason(trimToNull(reason));
        DataAnonymizationRequest saved = requestRepository.save(request);
        auditEventService.write(requesterAccountId, requesterAccountId, "ANONYMIZATION_REQUESTED", request.getReason());
        return toResponse(saved);
    }

    @Transactional
    public AnonymizationRequestResponse approveAndProcess(UUID actorAccountId, UUID requestId) {
        DataAnonymizationRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new AppException("IAM_ANONYMIZATION_NOT_FOUND", "Anonymization request not found", HttpStatus.NOT_FOUND));
        if (request.getStatus() == AnonymizationRequestStatus.COMPLETED) {
            return toResponse(request);
        }

        Account target = request.getTarget();
        String anonSuffix = target.getId().toString().replace("-", "");
        target.setPhoneNumber(("anon-" + anonSuffix).substring(0, 32));
        target.setEmail("anon-" + anonSuffix + "@anonymized.local");
        target.setFullName("Anonymized Account");
        target.setPasswordHash("ANONYMIZED");
        target.setStatus(AccountStatus.ANONYMIZED);
        refreshTokenService.revokeAll(target);

        request.setStatus(AnonymizationRequestStatus.COMPLETED);
        request.setResolvedBy(actorAccountId);
        request.setResolvedAt(Instant.now());
        auditEventService.write(actorAccountId, target.getId(), "ACCOUNT_ANONYMIZED", "Request " + request.getId());
        return toResponse(request);
    }

    private Account requireAccount(UUID accountId) {
        return accountRepository.findById(accountId)
                .orElseThrow(() -> new AppException("AUTH_ACCOUNT_NOT_FOUND", "Account not found", HttpStatus.NOT_FOUND));
    }

    private String trimToNull(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        return value.trim();
    }

    private AnonymizationRequestResponse toResponse(DataAnonymizationRequest request) {
        return new AnonymizationRequestResponse(
                request.getId(),
                request.getRequester().getId(),
                request.getTarget().getId(),
                request.getStatus(),
                request.getReason(),
                request.getCreatedAt(),
                request.getResolvedAt()
        );
    }
}
