package com.ventourkids.features.booking.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.booking.dto.ContractTemplateResponse;
import com.ventourkids.features.booking.dto.PublishContractTemplateRequest;
import com.ventourkids.features.booking.service.ContractTemplateService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class ContractTemplateController {
    private final ContractTemplateService contractTemplateService;

    public ContractTemplateController(ContractTemplateService contractTemplateService) {
        this.contractTemplateService = contractTemplateService;
    }

    @GetMapping("/api/v1/contract-templates")
    @PreAuthorize("hasAuthority('CONTRACT_APPROVE')")
    public ResponseEntity<ApiResponse<List<ContractTemplateResponse>>> list() {
        return ResponseEntity.ok(ApiResponse.success("Contract templates", contractTemplateService.listTemplates()));
    }

    @GetMapping("/api/v1/contract-templates/active")
    @PreAuthorize("hasAnyAuthority('CONTRACT_MANAGE', 'CONTRACT_APPROVE')")
    public ResponseEntity<ApiResponse<ContractTemplateResponse>> active() {
        return ResponseEntity.ok(ApiResponse.success("Active contract template", contractTemplateService.activeTemplate()));
    }

    /** Canonical draft HTML (seeder). Load into editor then publish — does not overwrite ACTIVE. */
    @GetMapping("/api/v1/contract-templates/canonical")
    @PreAuthorize("hasAuthority('CONTRACT_APPROVE')")
    public ResponseEntity<ApiResponse<ContractTemplateResponse>> canonical() {
        return ResponseEntity.ok(ApiResponse.success(
                "Canonical contract template draft", contractTemplateService.canonicalDraft()));
    }

    /** Publishes a new immutable version and retires the previously active template. */
    @PostMapping("/api/v1/contract-templates")
    @PreAuthorize("hasAuthority('CONTRACT_APPROVE')")
    public ResponseEntity<ApiResponse<ContractTemplateResponse>> publish(
            @Valid @RequestBody PublishContractTemplateRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Contract template published",
                contractTemplateService.publishTemplate(request)));
    }
}
