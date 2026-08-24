package com.ventourkids.features.identity.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.identity.dto.AnonymizationCreateRequest;
import com.ventourkids.features.identity.dto.AnonymizationRequestResponse;
import com.ventourkids.features.identity.service.AnonymizationService;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/privacy/anonymization-requests")
public class AnonymizationController {
    private final AnonymizationService anonymizationService;

    public AnonymizationController(AnonymizationService anonymizationService) {
        this.anonymizationService = anonymizationService;
    }

    // LEGACY (SRS audit 2026-08-15): removed from use case list as UC-08 "Request Account
    // Anonymization" — no web or mobile screen calls this endpoint. Kept live for direct API
    // consumers; wire up a real FE screen before re-adding as a use case.
    @PostMapping
    public ApiResponse<AnonymizationRequestResponse> requestOwnAnonymization(
            Authentication authentication,
            @Valid @RequestBody(required = false) AnonymizationCreateRequest request
    ) {
        String reason = request == null ? null : request.reason();
        return ApiResponse.success(
                "Anonymization request submitted",
                anonymizationService.requestOwnAnonymization(accountId(authentication), reason)
        );
    }

    // LEGACY (SRS audit 2026-08-15): removed from use case list as UC-09 "Approve Anonymization
    // Request" — no Admin screen calls this endpoint. Kept live for direct API consumers.
    @PostMapping("/{requestId}/approve")
    public ApiResponse<AnonymizationRequestResponse> approve(
            Authentication authentication,
            @PathVariable UUID requestId
    ) {
        return ApiResponse.success(
                "Account anonymized",
                anonymizationService.approveAndProcess(accountId(authentication), requestId)
        );
    }

    private UUID accountId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}
