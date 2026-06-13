package com.ktbms.iam.controller;

import com.ktbms.iam.domain.entity.User;
import com.ktbms.iam.dto.request.AnonymizationRequestDto;
import com.ktbms.iam.dto.response.AnonymizationResponse;
import com.ktbms.iam.service.AnonymizationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/**
 * Privacy / data anonymization endpoints.
 * UC-AUTH-07:
 *   POST   /api/v1/privacy/anonymization-requests         — create request
 *   POST   /api/v1/privacy/anonymization-requests/{id}/approve  — admin approve
 *   POST   /api/v1/privacy/anonymization-requests/{id}/process  — admin process
 */
@RestController
@RequestMapping("/api/v1/privacy/anonymization-requests")
@RequiredArgsConstructor
public class AnonymizationController {

    private final AnonymizationService anonymizationService;

    /**
     * Any authenticated user can submit an anonymization request for their own account.
     * Admin can submit for any account.
     */
    @PostMapping
    public ResponseEntity<AnonymizationResponse> requestAnonymization(
        @RequestBody @Valid AnonymizationRequestDto dto,
        @RequestAttribute("_iam_user") User currentUser
    ) {
        AnonymizationResponse response =
            anonymizationService.requestAnonymization(currentUser.getId(), dto);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /**
     * Admin: approve a pending anonymization request.
     */
    @PostMapping("/{requestId}/approve")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<AnonymizationResponse> approveRequest(
        @PathVariable UUID requestId,
        @RequestAttribute("_iam_user") User currentAdmin,
        @RequestParam(required = false) String correlationId
    ) {
        return ResponseEntity.ok(
            anonymizationService.approveRequest(requestId, currentAdmin.getId(), correlationId));
    }

    /**
     * Admin: execute the approved anonymization request.
     * This is the irreversible step — PII fields are blanked (ADR-004).
     */
    @PostMapping("/{requestId}/process")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<AnonymizationResponse> processRequest(
        @PathVariable UUID requestId,
        @RequestAttribute("_iam_user") User currentAdmin,
        @RequestParam(required = false) String correlationId
    ) {
        return ResponseEntity.ok(
            anonymizationService.processAnonymization(requestId, currentAdmin.getId(), correlationId));
    }
}
