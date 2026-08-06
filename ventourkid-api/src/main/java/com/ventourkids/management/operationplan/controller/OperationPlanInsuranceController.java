package com.ventourkids.management.operationplan.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.management.operationplan.dto.InsuranceDocumentResponse;
import com.ventourkids.management.operationplan.service.OperationPlanInsuranceService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

/** Group travel insurance (G16) — scan upload, TM verify → VERIFIED. */
@RestController
@RequestMapping("/api/v1/operation-plans/{planId}/insurances")
public class OperationPlanInsuranceController {

    private final OperationPlanInsuranceService insuranceService;
    private final OperationPlanActorResolver actorResolver;

    public OperationPlanInsuranceController(OperationPlanInsuranceService insuranceService,
            OperationPlanActorResolver actorResolver) {
        this.insuranceService = insuranceService;
        this.actorResolver = actorResolver;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('OPERATIONPLAN_VIEW')")
    public ResponseEntity<ApiResponse<List<InsuranceDocumentResponse>>> findAll(@PathVariable UUID planId) {
        return ResponseEntity.ok(ApiResponse.success("Operation plan insurance documents",
                insuranceService.findByPlan(planId)));
    }

    @PostMapping(consumes = "multipart/form-data")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<InsuranceDocumentResponse>> upload(
            @PathVariable UUID planId,
            @RequestParam("file") MultipartFile file,
            Authentication authentication) {
        OperationPlanActor actor = actorResolver.resolve(authentication);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Insurance document uploaded",
                insuranceService.upload(planId, file, actor.accountId())));
    }

    @PatchMapping("/{insuranceDocumentId}/verify")
    @PreAuthorize("hasAuthority('OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<InsuranceDocumentResponse>> verify(
            @PathVariable UUID planId,
            @PathVariable UUID insuranceDocumentId,
            Authentication authentication) {
        OperationPlanActor actor = actorResolver.resolve(authentication);
        return ResponseEntity.ok(ApiResponse.success("Insurance document verified",
                insuranceService.verify(planId, insuranceDocumentId, actor.accountId())));
    }

    @DeleteMapping("/{insuranceDocumentId}")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable UUID planId,
            @PathVariable UUID insuranceDocumentId) {
        insuranceService.delete(planId, insuranceDocumentId);
        return ResponseEntity.ok(ApiResponse.success("Insurance document removed", null));
    }
}
