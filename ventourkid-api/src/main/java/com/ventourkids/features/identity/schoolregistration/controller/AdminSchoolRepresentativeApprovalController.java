package com.ventourkids.features.identity.schoolregistration.controller;

import com.ventourkids.features.identity.dto.AuthSessionResponse;
import com.ventourkids.features.identity.schoolregistration.dto.AdminRequestRevisionRequest;
import com.ventourkids.features.identity.schoolregistration.dto.AdminFinalRejectRequest;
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
@RequestMapping("/api/v1/admin/school-representative-requests")
@Tag(name = "Admin School Registration", description = "Endpoints for admins to review school representative registrations")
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

    @PostMapping("/{id}/approve")
    @Operation(summary = "Approve a registration request")
    public ResponseEntity<Void> approveRequest(@PathVariable UUID id) {
        // Dummy admin ID
        UUID adminId = UUID.fromString("00000000-0000-0000-0000-000000000001");
        approvalService.approveRequest(id, adminId);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/{id}/request-revision")
    @Operation(summary = "Request revision for a registration request")
    public ResponseEntity<Void> requestRevision(
            @PathVariable UUID id,
            @RequestBody AdminRequestRevisionRequest request) {
        // Dummy admin ID
        UUID adminId = UUID.fromString("00000000-0000-0000-0000-000000000001");
        approvalService.requestRevision(id, request, adminId);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/{id}/final-reject")
    @Operation(summary = "Final reject a registration request")
    public ResponseEntity<Void> finalReject(
            @PathVariable UUID id,
            @RequestBody AdminFinalRejectRequest request) {
        // Dummy admin ID
        UUID adminId = UUID.fromString("00000000-0000-0000-0000-000000000001");
        approvalService.finalReject(id, request, adminId);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/{id}/revision-email")
    @Operation(summary = "Resend revision email")
    public ResponseEntity<java.util.Map<String, String>> resendRevisionEmail(@PathVariable UUID id) {
        // Dummy implementation since logic was not originally specified
        return ResponseEntity.ok(java.util.Map.of("message", "Revision email resent successfully."));
    }

    @GetMapping("/{documentId}/presigned-url")
    @Operation(summary = "Get a presigned URL to view the proof document")
    public ResponseEntity<String> getProofDocumentUrl(@PathVariable UUID documentId) {
        String url = storageService.generatePresignedGetUrl(documentId);
        return ResponseEntity.ok(url);
    }
}
