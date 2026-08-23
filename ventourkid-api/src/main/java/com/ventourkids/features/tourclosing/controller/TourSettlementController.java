package com.ventourkids.features.tourclosing.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.tourclosing.dto.TourSettlementResponse;
import com.ventourkids.features.tourclosing.dto.TourSettlementUpsertRequest;
import com.ventourkids.features.tourclosing.service.TourSettlementService;
import com.ventourkids.management.operationplan.controller.OperationPlanActor;
import com.ventourkids.management.operationplan.controller.OperationPlanActorResolver;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/operation-plans/{operationPlanId}/settlement")
public class TourSettlementController {

    private final TourSettlementService tourSettlementService;
    private final OperationPlanActorResolver operationPlanActorResolver;

    public TourSettlementController(
            TourSettlementService tourSettlementService,
            OperationPlanActorResolver operationPlanActorResolver) {
        this.tourSettlementService = tourSettlementService;
        this.operationPlanActorResolver = operationPlanActorResolver;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_VIEW', 'OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE', 'BOOKING_VIEW', 'BOOKING_MANAGE')")
    public ResponseEntity<ApiResponse<TourSettlementResponse>> get(
            @PathVariable UUID operationPlanId) {
        return ResponseEntity.ok(ApiResponse.success("Tour settlement",
                tourSettlementService.getOrPreview(operationPlanId)));
    }

    @PutMapping
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE', 'BOOKING_MANAGE')")
    public ResponseEntity<ApiResponse<TourSettlementResponse>> upsert(
            @PathVariable UUID operationPlanId,
            @Valid @RequestBody TourSettlementUpsertRequest request,
            Authentication authentication) {
        OperationPlanActor actor = operationPlanActorResolver.resolve(authentication);
        UUID actorId = actor.accountId() != null
                ? actor.accountId()
                : UUID.fromString(authentication.getName());
        return ResponseEntity.ok(ApiResponse.success(
                request.confirm() ? "Tour settlement confirmed" : "Tour settlement saved",
                tourSettlementService.upsert(operationPlanId, actorId, request)));
    }

    @GetMapping("/appendix")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_VIEW', 'OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE', 'BOOKING_VIEW', 'BOOKING_MANAGE')")
    public ResponseEntity<byte[]> exportAppendix(@PathVariable UUID operationPlanId) {
        byte[] docx = tourSettlementService.exportAppendixDocx(operationPlanId);
        return ResponseEntity.ok()
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"phu-luc-hop-dong-" + operationPlanId + ".docx\"")
                .contentType(org.springframework.http.MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                .body(docx);
    }
}
