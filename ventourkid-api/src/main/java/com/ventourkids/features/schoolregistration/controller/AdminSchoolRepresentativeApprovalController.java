package com.ventourkids.features.schoolregistration.controller;

import com.ventourkids.features.identity.entity.RegistrationRequestStatus;
import com.ventourkids.features.schoolregistration.dto.AdminFinalRejectRequest;
import com.ventourkids.features.schoolregistration.dto.AdminRequestRevisionRequest;
import com.ventourkids.features.schoolregistration.dto.RegistrationRequestFilterDto;
import com.ventourkids.features.schoolregistration.dto.SchoolRepRegistrationDto;
import com.ventourkids.features.schoolregistration.service.AdminSchoolRepresentativeApprovalService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/school-registrations")
@Tag(name = "Admin School Registration", description = "Endpoints for admins to review school representative registrations")
@PreAuthorize("hasAuthority('APPROVAL_VIEW')")
@RequiredArgsConstructor
public class AdminSchoolRepresentativeApprovalController {

    private final AdminSchoolRepresentativeApprovalService approvalService;

    @GetMapping
    @Operation(summary = "Get list of registrations with dynamic filters")
    public ResponseEntity<Page<SchoolRepRegistrationDto>> getRegistrations(
            @RequestParam(required = false) RegistrationRequestStatus status,
            @RequestParam(required = false) String schoolName,
            @RequestParam(required = false) String fullName,
            @RequestParam(required = false) String phone,
            @RequestParam(required = false) String email,
            @RequestParam(required = false) Instant dateFrom,
            @RequestParam(required = false) Instant dateTo,
            Pageable pageable) {

        RegistrationRequestFilterDto filter = new RegistrationRequestFilterDto(
                status, schoolName, fullName, phone, email, dateFrom, dateTo
        );
        return ResponseEntity.ok(approvalService.getRegistrations(filter, pageable));
    }

    @PostMapping("/{id}/approve")
    @Operation(summary = "Approve a registration request")
    public ResponseEntity<Void> approveRequest(@PathVariable UUID id, Authentication authentication) {
        UUID adminId = UUID.fromString(authentication.getName());
        approvalService.approveRegistration(id, adminId);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/{id}/request-revision")
    @Operation(summary = "Request revision for a registration request")
    public ResponseEntity<Void> requestRevision(
            @PathVariable UUID id,
            @RequestBody AdminRequestRevisionRequest request,
            Authentication authentication) {
        UUID adminId = UUID.fromString(authentication.getName());
        approvalService.requestRevision(id, adminId, request.reason());
        return ResponseEntity.ok().build();
    }

    @PostMapping("/{id}/reject")
    @Operation(summary = "Final reject a registration request")
    public ResponseEntity<Void> rejectRegistration(
            @PathVariable UUID id,
            @RequestBody AdminFinalRejectRequest request,
            Authentication authentication) {
        UUID adminId = UUID.fromString(authentication.getName());
        approvalService.rejectRegistration(id, adminId, request.reason());
        return ResponseEntity.ok().build();
    }

    @GetMapping("/{id}/proof-document")
    @Operation(summary = "Get a presigned URL to view the proof document")
    public ResponseEntity<String> getProofDocumentUrl(@PathVariable UUID id) {
        String url = approvalService.getProofDocumentPresignedUrl(id);
        return ResponseEntity.ok(url);
    }
}
