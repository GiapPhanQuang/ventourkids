package com.ventourkids.management.operationplan.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.management.operationplan.dto.AssignGroupGuideRequest;
import com.ventourkids.management.operationplan.dto.AssignGroupTrackerRequest;
import com.ventourkids.management.operationplan.dto.AssignGroupVehicleRequest;
import com.ventourkids.management.operationplan.dto.CreateOperationGroupRequest;
import com.ventourkids.management.operationplan.dto.OperationGroupResponse;
import com.ventourkids.management.operationplan.dto.UpdateOperationGroupRequest;
import com.ventourkids.management.operationplan.service.OperationGroupService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Nhóm hiện trường (EDS-002 §7) — CRUD + gán xe/HDV/tracker + xếp học sinh, chỉ lead OPERATOR/TM. */
@RestController
@RequestMapping("/api/v1/operation-plans/{planId}/groups")
public class OperationGroupController {

    private final OperationGroupService groupService;
    private final OperationPlanActorResolver actorResolver;

    public OperationGroupController(OperationGroupService groupService, OperationPlanActorResolver actorResolver) {
        this.groupService = groupService;
        this.actorResolver = actorResolver;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('OPERATIONPLAN_VIEW')")
    public ResponseEntity<ApiResponse<List<OperationGroupResponse>>> findAll(@PathVariable UUID planId) {
        return ResponseEntity.ok(ApiResponse.success("Operation groups", groupService.findByPlan(planId)));
    }

    @PostMapping
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<OperationGroupResponse>> create(@PathVariable UUID planId,
            @Valid @RequestBody CreateOperationGroupRequest req, Authentication authentication) {
        OperationPlanActor actor = actorResolver.resolve(authentication);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Operation group created",
                groupService.create(planId, req, actor.accountId(), actor.isManagerOrAdmin())));
    }

    @PatchMapping("/{groupId}")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<OperationGroupResponse>> update(@PathVariable UUID planId,
            @PathVariable UUID groupId, @Valid @RequestBody UpdateOperationGroupRequest req,
            Authentication authentication) {
        OperationPlanActor actor = actorResolver.resolve(authentication);
        return ResponseEntity.ok(ApiResponse.success("Operation group updated",
                groupService.update(planId, groupId, req, actor.accountId(), actor.isManagerOrAdmin())));
    }

    @DeleteMapping("/{groupId}")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable UUID planId, @PathVariable UUID groupId,
            Authentication authentication) {
        OperationPlanActor actor = actorResolver.resolve(authentication);
        groupService.delete(planId, groupId, actor.accountId(), actor.isManagerOrAdmin());
        return ResponseEntity.ok(ApiResponse.success("Operation group deleted", null));
    }

    @PatchMapping("/{groupId}/vehicle")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<OperationGroupResponse>> assignVehicle(@PathVariable UUID planId,
            @PathVariable UUID groupId, @RequestBody AssignGroupVehicleRequest req,
            Authentication authentication) {
        OperationPlanActor actor = actorResolver.resolve(authentication);
        return ResponseEntity.ok(ApiResponse.success("Vehicle assigned",
                groupService.assignVehicle(planId, groupId, req, actor.accountId(), actor.isManagerOrAdmin())));
    }

    @PatchMapping("/{groupId}/guide")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<OperationGroupResponse>> assignGuide(@PathVariable UUID planId,
            @PathVariable UUID groupId, @RequestBody AssignGroupGuideRequest req,
            Authentication authentication) {
        OperationPlanActor actor = actorResolver.resolve(authentication);
        return ResponseEntity.ok(ApiResponse.success("Guide assigned",
                groupService.assignGuide(planId, groupId, req, actor.accountId(), actor.isManagerOrAdmin())));
    }

    @PatchMapping("/{groupId}/tracker")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<OperationGroupResponse>> assignTracker(@PathVariable UUID planId,
            @PathVariable UUID groupId, @RequestBody AssignGroupTrackerRequest req,
            Authentication authentication) {
        OperationPlanActor actor = actorResolver.resolve(authentication);
        return ResponseEntity.ok(ApiResponse.success("Tracker assigned",
                groupService.assignTracker(planId, groupId, req, actor.accountId(), actor.isManagerOrAdmin())));
    }
}
