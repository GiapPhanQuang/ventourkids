package com.ventourkids.features.identity.service;

import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.AccountRole;
import com.ventourkids.features.identity.entity.AccountStatus;
import com.ventourkids.features.identity.entity.AnonymizationRequestStatus;
import com.ventourkids.features.identity.entity.DataAnonymizationRequest;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.features.identity.repository.DataAnonymizationRequestRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AnonymizationServiceTest {
    private AccountRepository accountRepository;
    private DataAnonymizationRequestRepository requestRepository;
    private RefreshTokenService refreshTokenService;
    private AuditEventService auditEventService;
    private AnonymizationService service;

    @BeforeEach
    void setUp() {
        accountRepository = mock(AccountRepository.class);
        requestRepository = mock(DataAnonymizationRequestRepository.class);
        refreshTokenService = mock(RefreshTokenService.class);
        auditEventService = mock(AuditEventService.class);
        service = new AnonymizationService(
                accountRepository,
                requestRepository,
                refreshTokenService,
                auditEventService
        );
    }

    @Test
    void requestOwnAnonymizationCreatesRequestAndAuditEvent() {
        Account requester = account();
        when(accountRepository.findById(requester.getId())).thenReturn(Optional.of(requester));
        when(requestRepository.save(org.mockito.ArgumentMatchers.any(DataAnonymizationRequest.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        service.requestOwnAnonymization(requester.getId(), "privacy request");

        verify(requestRepository).save(org.mockito.ArgumentMatchers.any(DataAnonymizationRequest.class));
        verify(auditEventService).write(
                requester.getId(),
                requester.getId(),
                "ANONYMIZATION_REQUESTED",
                "privacy request"
        );
    }

    @Test
    void approveAnonymizationReplacesIdentifiersRevokesSessionsAndCompletesRequest() {
        UUID actorId = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();
        Account target = account();
        DataAnonymizationRequest request = new DataAnonymizationRequest();
        request.setId(requestId);
        request.setRequester(target);
        request.setTarget(target);
        when(requestRepository.findById(requestId)).thenReturn(Optional.of(request));

        service.approveAndProcess(actorId, requestId);

        assertEquals(AccountStatus.ANONYMIZED, target.getStatus());
        assertEquals("Anonymized Account", target.getFullName());
        assertTrue(target.getPhoneNumber().startsWith("anon-"));
        assertTrue(target.getEmail().endsWith("@anonymized.local"));
        assertEquals(AnonymizationRequestStatus.COMPLETED, request.getStatus());
        verify(refreshTokenService).revokeAll(target);
        verify(auditEventService).write(actorId, target.getId(), "ACCOUNT_ANONYMIZED", "Request " + requestId);
    }

    private Account account() {
        Account account = new Account();
        account.setId(UUID.randomUUID());
        account.setPhoneNumber("+84901234567");
        account.setEmail("parent@example.com");
        account.setFullName("Parent User");
        account.setPasswordHash("hash");
        account.setRole(AccountRole.PARENT);
        account.setStatus(AccountStatus.ACTIVE);
        return account;
    }
}
