package com.ventourkids.management.operationplan.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.management.operationplan.dto.CreatePlanItemRequest;
import com.ventourkids.management.operationplan.dto.OperationPlanItemResponse;
import com.ventourkids.management.operationplan.dto.UpdatePlanItemRequest;
import com.ventourkids.management.operationplan.service.OperationPlanService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/operation-plans/{planId}/plan-items")
public class OperationPlanItemController {

    private final OperationPlanService operationPlanService;
    private final OperationPlanActorResolver actorResolver;

    public OperationPlanItemController(OperationPlanService operationPlanService,
            OperationPlanActorResolver actorResolver) {
        this.operationPlanService = operationPlanService;
        this.actorResolver = actorResolver;
    }

    @PostMapping
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<OperationPlanItemResponse>> create(@PathVariable UUID planId,
            @RequestBody CreatePlanItemRequest req, Authentication authentication) {
        OperationPlanActor actor = actorResolver.resolve(authentication);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Plan item created",
                operationPlanService.createPlanItem(planId, req, actor.accountId(), actor.isManagerOrAdmin())));
    }

    @PatchMapping("/{itemId}")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<OperationPlanItemResponse>> update(@PathVariable UUID planId,
            @PathVariable UUID itemId, @RequestBody UpdatePlanItemRequest req, Authentication authentication) {
        OperationPlanActor actor = actorResolver.resolve(authentication);
        return ResponseEntity.ok(ApiResponse.success("Plan item updated",
                operationPlanService.updatePlanItem(planId, itemId, req, actor.accountId(),
                        actor.isManagerOrAdmin())));
    }

    @DeleteMapping("/{itemId}")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable UUID planId, @PathVariable UUID itemId,
            Authentication authentication) {
        OperationPlanActor actor = actorResolver.resolve(authentication);
        operationPlanService.deletePlanItem(planId, itemId, actor.accountId(), actor.isManagerOrAdmin());
        return ResponseEntity.ok(ApiResponse.success("Plan item deleted", null));
    }
}
