package com.ventourkids.features.booking.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.booking.dto.ContractResponse;
import com.ventourkids.features.booking.entity.ContractStatus;
import com.ventourkids.features.booking.service.ContractService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
public class ContractController {

    private final ContractService contractService;
    private final BookingActorResolver actorResolver;

    public ContractController(ContractService contractService, BookingActorResolver actorResolver) {
        this.contractService = contractService;
        this.actorResolver = actorResolver;
    }

    @PostMapping(value = "/api/v1/booking-versions/{bookingVersionId}/contracts", consumes = "multipart/form-data")
    @PreAuthorize("hasRole('SALES_STAFF')")
    public ResponseEntity<ApiResponse<ContractResponse>> upload(@PathVariable UUID bookingVersionId,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "contractTemplateId", required = false) UUID contractTemplateId,
            Authentication authentication) {
        BookingActor actor = actorResolver.resolve(authentication);
        ContractResponse response = contractService.upload(bookingVersionId, file, contractTemplateId,
                actor.profileId(), actor.accountId());
        return ResponseEntity.status(201).body(ApiResponse.success("Contract uploaded successfully", response));
    }

    @PatchMapping("/api/v1/contracts/{id}/submit")
    @PreAuthorize("hasRole('SALES_STAFF')")
    public ResponseEntity<ApiResponse<ContractResponse>> submit(@PathVariable UUID id, Authentication authentication) {
        BookingActor actor = actorResolver.resolve(authentication);
        ContractResponse response = contractService.submit(id, actor.profileId(), actor.accountId());
        return ResponseEntity.ok(ApiResponse.success("Contract submitted for approval", response));
    }

    @PatchMapping("/api/v1/contracts/{id}/approve")
    @PreAuthorize("hasRole('TOUR_MANAGER')")
    public ResponseEntity<ApiResponse<ContractResponse>> approve(@PathVariable UUID id, Authentication authentication) {
        BookingActor actor = actorResolver.resolve(authentication);
        ContractResponse response = contractService.approve(id, actor.profileId(), actor.accountId());
        return ResponseEntity.ok(ApiResponse.success("Contract approved successfully", response));
    }

    @PatchMapping("/api/v1/contracts/{id}/reject")
    @PreAuthorize("hasRole('TOUR_MANAGER')")
    public ResponseEntity<ApiResponse<ContractResponse>> reject(@PathVariable UUID id,
            @RequestBody RejectRequest req, Authentication authentication) {
        BookingActor actor = actorResolver.resolve(authentication);
        ContractResponse response = contractService.reject(id, req.reason(), actor.profileId(), actor.accountId());
        return ResponseEntity.ok(ApiResponse.success("Contract rejected", response));
    }

    @GetMapping("/api/v1/contracts")
    @PreAuthorize("hasRole('TOUR_MANAGER')")
    public ResponseEntity<ApiResponse<List<ContractResponse>>> findByStatus(
            @RequestParam(defaultValue = "SUBMITTED") ContractStatus status) {
        List<ContractResponse> response = contractService.findByStatus(status);
        return ResponseEntity.ok(ApiResponse.success("Contracts retrieved successfully", response));
    }

    @GetMapping("/api/v1/contracts/{id}")
    public ResponseEntity<ApiResponse<ContractResponse>> findById(@PathVariable UUID id, Authentication authentication) {
        BookingActor actor = actorResolver.resolve(authentication);
        ContractResponse response = contractService.findById(id, actor.profileId(), actor.roles());
        return ResponseEntity.ok(ApiResponse.success("Contract retrieved successfully", response));
    }

    public record RejectRequest(String reason) {
    }
}
