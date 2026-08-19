package com.ventourkids.features.booking.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.booking.dto.ConfirmContractAmountsRequest;
import com.ventourkids.features.booking.dto.ContractResponse;
import com.ventourkids.features.booking.dto.ContractRevenueItemResponse;
import com.ventourkids.features.booking.dto.CreateContractRequest;
import com.ventourkids.features.booking.dto.UpdateContractClausesRequest;
import com.ventourkids.features.booking.service.ContractService;
import jakarta.validation.Valid;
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

    @PostMapping("/api/v1/booking-versions/{bookingVersionId}/contracts")
    @PreAuthorize("hasAuthority('CONTRACT_MANAGE')")
    public ResponseEntity<ApiResponse<ContractResponse>> createDraft(@PathVariable UUID bookingVersionId,
            @Valid @RequestBody(required = false) CreateContractRequest req, Authentication authentication) {
        BookingActor actor = actorResolver.resolve(authentication);
        CreateContractRequest body = req != null ? req : new CreateContractRequest();
        ContractResponse response = contractService.createDraft(bookingVersionId, body.getContractTemplateId(),
                body.getContent(), actor.profileId(), actor.accountId());
        return ResponseEntity.status(201).body(ApiResponse.success("Contract draft created successfully", response));
    }

    @PatchMapping(value = "/api/v1/contracts/{id}/signed-file", consumes = "multipart/form-data")
    @PreAuthorize("hasAuthority('CONTRACT_MANAGE') or hasRole('SCHOOL_REPRESENTATIVE')")
    public ResponseEntity<ApiResponse<ContractResponse>> attachSignedFile(@PathVariable UUID id,
            @RequestParam("file") MultipartFile file, Authentication authentication) {
        BookingActor actor = actorResolver.resolve(authentication);
        ContractResponse response = contractService.attachSignedFile(id, file, actor.profileId(), actor.roles(),
                actor.accountId());
        return ResponseEntity.ok(ApiResponse.success("Signed contract file attached successfully", response));
    }

    @PostMapping("/api/v1/contracts/{id}/extract-amounts")
    @PreAuthorize("hasAuthority('CONTRACT_MANAGE')")
    public ResponseEntity<ApiResponse<ContractResponse>> extractAmounts(@PathVariable UUID id,
            Authentication authentication) {
        BookingActor actor = actorResolver.resolve(authentication);
        ContractResponse response = contractService.extractAmounts(id, actor.profileId(), actor.roles(),
                actor.accountId());
        return ResponseEntity.ok(ApiResponse.success("Contract amounts extracted", response));
    }

    @PatchMapping("/api/v1/contracts/{id}/confirm-amounts")
    @PreAuthorize("hasAuthority('CONTRACT_MANAGE')")
    public ResponseEntity<ApiResponse<ContractResponse>> confirmAmounts(@PathVariable UUID id,
            @Valid @RequestBody ConfirmContractAmountsRequest request, Authentication authentication) {
        BookingActor actor = actorResolver.resolve(authentication);
        ContractResponse response = contractService.confirmAmounts(id, request, actor.profileId(), actor.accountId());
        return ResponseEntity.ok(ApiResponse.success("Contract amounts confirmed", response));
    }

    @GetMapping("/api/v1/contracts/revenue")
    @PreAuthorize("hasAnyAuthority('CONTRACT_MANAGE', 'CONTRACT_APPROVE', 'BOOKING_VIEW')")
    public ResponseEntity<ApiResponse<List<ContractRevenueItemResponse>>> listRevenue() {
        return ResponseEntity.ok(ApiResponse.success("Recognized contract revenue",
                contractService.listRecognizedRevenue()));
    }

    /** Gửi duyệt nội dung TRƯỚC khi ký — routing có điều kiện (ADR-ALT-02): có thể auto-approve. */
    @PatchMapping("/api/v1/contracts/{id}/submit-review")
    @PreAuthorize("hasAuthority('CONTRACT_MANAGE')")
    public ResponseEntity<ApiResponse<ContractResponse>> submitReview(@PathVariable UUID id,
            Authentication authentication) {
        BookingActor actor = actorResolver.resolve(authentication);
        ContractResponse response = contractService.submitReview(id, actor.profileId(), actor.accountId());
        return ResponseEntity.ok(ApiResponse.success("Contract submitted for review", response));
    }

    /** Hoàn tất hợp đồng SIGNED — kênh OFFLINE: contract-as-acceptance (ADR-ALT-02). */
    @PatchMapping("/api/v1/contracts/{id}/finalize")
    @PreAuthorize("hasAuthority('CONTRACT_MANAGE')")
    public ResponseEntity<ApiResponse<ContractResponse>> finalizeSignedContract(@PathVariable UUID id,
            Authentication authentication) {
        BookingActor actor = actorResolver.resolve(authentication);
        ContractResponse response = contractService.finalizeSignedContract(id, actor.profileId(), actor.accountId());
        return ResponseEntity.ok(ApiResponse.success("Contract finalized and tour confirmed", response));
    }

    /** Sale sửa câu chữ điều khoản khi còn DRAFT (clause editable=true) — không cần tải/upload file. */
    @PatchMapping("/api/v1/contracts/{id}/clauses")
    @PreAuthorize("hasAuthority('CONTRACT_MANAGE')")
    public ResponseEntity<ApiResponse<ContractResponse>> updateClauses(@PathVariable UUID id,
            @Valid @RequestBody UpdateContractClausesRequest req, Authentication authentication) {
        BookingActor actor = actorResolver.resolve(authentication);
        ContractResponse response = contractService.updateClauses(id, req, actor.profileId(), actor.accountId());
        return ResponseEntity.ok(ApiResponse.success("Contract clauses updated", response));
    }

    /** Sales tự nguyện tái tạo DRAFT legacy để dùng template ACTIVE; không cho phép khi đã ký/gửi duyệt. */
    @PostMapping("/api/v1/contracts/{id}/regenerate-from-active-template")
    @PreAuthorize("hasAuthority('CONTRACT_MANAGE')")
    public ResponseEntity<ApiResponse<ContractResponse>> regenerateFromActiveTemplate(@PathVariable UUID id,
            Authentication authentication) {
        BookingActor actor = actorResolver.resolve(authentication);
        ContractResponse response = contractService.regenerateFromActiveTemplate(id, actor.profileId(), actor.roles(),
                actor.accountId());
        return ResponseEntity.ok(ApiResponse.success("Contract regenerated from active template", response));
    }

    /** DOCX render server-side từ HTML snapshot TinyMCE — trả file thô, KHÔNG bọc ApiResponse envelope. */
    @GetMapping("/api/v1/contracts/{id}/export")
    public ResponseEntity<byte[]> export(@PathVariable UUID id) {
        byte[] docx = contractService.exportDocx(id);
        return ResponseEntity.ok()
                .header("Content-Type", "application/vnd.openxmlformats-officedocument.wordprocessingml.document")
                .header("Content-Disposition", "attachment; filename=\"hop-dong-" + id.toString().substring(0, 8) + ".docx\"")
                .body(docx);
    }

    @GetMapping("/api/v1/contracts/{id}")
    public ResponseEntity<ApiResponse<ContractResponse>> findById(@PathVariable UUID id, Authentication authentication) {
        BookingActor actor = actorResolver.resolve(authentication);
        ContractResponse response = contractService.findById(id, actor.profileId(), actor.roles());
        return ResponseEntity.ok(ApiResponse.success("Contract retrieved successfully", response));
    }

    /** Active contract for a booking version (or null) — Sales/School-Rep "Contract" tab. */
    @GetMapping("/api/v1/booking-versions/{bookingVersionId}/contract")
    public ResponseEntity<ApiResponse<ContractResponse>> findActiveByBookingVersion(
            @PathVariable UUID bookingVersionId, Authentication authentication) {
        BookingActor actor = actorResolver.resolve(authentication);
        ContractResponse response = contractService.findActiveByBookingVersion(bookingVersionId, actor.profileId(),
                actor.roles());
        return ResponseEntity.ok(ApiResponse.success("Contract retrieved successfully", response));
    }

}
