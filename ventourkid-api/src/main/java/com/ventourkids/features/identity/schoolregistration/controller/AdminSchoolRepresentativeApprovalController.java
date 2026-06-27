package com.ventourkids.features.identity.schoolregistration.controller;

import com.ventourkids.features.identity.dto.AuthSessionResponse;
import com.ventourkids.features.identity.schoolregistration.dto.AdminRegistrationActionCommand;
import com.ventourkids.features.identity.schoolregistration.service.AdminSchoolRepresentativeApprovalService;
import com.ventourkids.features.identity.schoolregistration.service.ProofDocumentStorageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/school-registrations")
@Tag(name = "Admin School Approval", description = "Endpoints for admin to review school registrations")
@PreAuthorize("hasRole('ADMIN')")
public class AdminSchoolRepresentativeApprovalController {

    private final AdminSchoolRepresentativeApprovalService approvalService;
    private final ProofDocumentStorageService storageService;

    public AdminSchoolRepresentativeApprovalController(
            AdminSchoolRepresentativeApprovalService approvalService,
            ProofDocumentStorageService storageService) {
        this.approvalService = approvalService;
        this.storageService = storageService;
    }

    @PostMapping("/approve")
    @Operation(summary = "Approve a school registration request")
    public ResponseEntity<Void> approveRequest(
            @RequestBody AdminRegistrationActionCommand command,
            @AuthenticationPrincipal AuthSessionResponse adminSession) {
        
        approvalService.approveRequest(command, adminSession.accountId());
        return ResponseEntity.ok().build();
    }

    @PostMapping("/request-revision")
    @Operation(summary = "Request revision for a school registration")
    public ResponseEntity<Void> requestRevision(
            @RequestBody AdminRegistrationActionCommand command,
            @AuthenticationPrincipal AuthSessionResponse adminSession) {
        
        approvalService.requestRevision(command, adminSession.accountId());
        return ResponseEntity.ok().build();
    }

    @PostMapping("/reject")
    @Operation(summary = "Final reject a school registration request")
    public ResponseEntity<Void> finalReject(
            @RequestBody AdminRegistrationActionCommand command,
            @AuthenticationPrincipal AuthSessionResponse adminSession) {
        
        approvalService.finalReject(command, adminSession.accountId());
        return ResponseEntity.ok().build();
    }

    @GetMapping("/{documentId}/presigned-url")
    @Operation(summary = "Get a presigned URL to view the proof document")
    public ResponseEntity<String> getProofDocumentUrl(@PathVariable UUID documentId) {
        String url = storageService.generatePresignedGetUrl(documentId);
        return ResponseEntity.ok(url);
    }
}
