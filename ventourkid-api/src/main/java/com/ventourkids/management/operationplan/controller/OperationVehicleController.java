package com.ventourkids.management.operationplan.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.management.operationplan.dto.AssignVehicleGuideRequest;
import com.ventourkids.management.operationplan.dto.AssignVehicleTrackerRequest;
import com.ventourkids.management.operationplan.dto.CreateOperationVehicleRequest;
import com.ventourkids.management.operationplan.dto.LinkVehicleRequest;
import com.ventourkids.management.operationplan.dto.OperationVehicleResponse;
import com.ventourkids.management.operationplan.dto.PlaceVehicleGuideRequest;
import com.ventourkids.management.operationplan.dto.UpdateOperationVehicleRequest;
import com.ventourkids.management.operationplan.service.OperationVehicleService;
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

/** Dòng xe trong plan (EDS-002 §7) — CRUD + gán xe thật từ registry (R2), chỉ lead OPERATOR/TM. */
@RestController
@RequestMapping("/api/v1/operation-plans/{planId}/vehicles")
public class OperationVehicleController {

    private final OperationVehicleService vehicleService;
    private final OperationPlanActorResolver actorResolver;

    public OperationVehicleController(OperationVehicleService vehicleService,
            OperationPlanActorResolver actorResolver) {
        this.vehicleService = vehicleService;
        this.actorResolver = actorResolver;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('OPERATIONPLAN_VIEW')")
    public ResponseEntity<ApiResponse<List<OperationVehicleResponse>>> findAll(@PathVariable UUID planId) {
        return ResponseEntity.ok(ApiResponse.success("Operation vehicles", vehicleService.findByPlan(planId)));
    }

    @PostMapping
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<OperationVehicleResponse>> create(@PathVariable UUID planId,
            @Valid @RequestBody CreateOperationVehicleRequest req, Authentication authentication) {
        OperationPlanActor actor = actorResolver.resolve(authentication);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Operation vehicle created",
                vehicleService.create(planId, req, actor.accountId(), actor.isManagerOrAdmin())));
    }

    @PatchMapping("/{vehicleRowId}")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<OperationVehicleResponse>> update(@PathVariable UUID planId,
            @PathVariable UUID vehicleRowId, @Valid @RequestBody UpdateOperationVehicleRequest req,
            Authentication authentication) {
        OperationPlanActor actor = actorResolver.resolve(authentication);
        return ResponseEntity.ok(ApiResponse.success("Operation vehicle updated",
                vehicleService.update(planId, vehicleRowId, req, actor.accountId(), actor.isManagerOrAdmin())));
    }

    @DeleteMapping("/{vehicleRowId}")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable UUID planId, @PathVariable UUID vehicleRowId,
            Authentication authentication) {
        OperationPlanActor actor = actorResolver.resolve(authentication);
        vehicleService.delete(planId, vehicleRowId, actor.accountId(), actor.isManagerOrAdmin());
        return ResponseEntity.ok(ApiResponse.success("Operation vehicle deleted", null));
    }

    @PatchMapping("/{vehicleRowId}/link")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<OperationVehicleResponse>> link(@PathVariable UUID planId,
            @PathVariable UUID vehicleRowId, @Valid @RequestBody LinkVehicleRequest req,
            Authentication authentication) {
        OperationPlanActor actor = actorResolver.resolve(authentication);
        return ResponseEntity.ok(ApiResponse.success("Registry vehicle linked",
                vehicleService.link(planId, vehicleRowId, req, actor.accountId(), actor.isManagerOrAdmin())));
    }

    @PatchMapping("/{vehicleRowId}/guide")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<OperationVehicleResponse>> assignGuide(@PathVariable UUID planId,
            @PathVariable UUID vehicleRowId, @RequestBody AssignVehicleGuideRequest req,
            Authentication authentication) {
        OperationPlanActor actor = actorResolver.resolve(authentication);
        return ResponseEntity.ok(ApiResponse.success("Guide assigned",
                vehicleService.assignGuide(planId, vehicleRowId, req, actor.accountId(), actor.isManagerOrAdmin())));
    }

    @PostMapping("/{vehicleRowId}/guide-placement")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<OperationVehicleResponse>> placeGuide(@PathVariable UUID planId,
            @PathVariable UUID vehicleRowId, @RequestBody PlaceVehicleGuideRequest req,
            Authentication authentication) {
        OperationPlanActor actor = actorResolver.resolve(authentication);
        return ResponseEntity.ok(ApiResponse.success("Guide placed on vehicle",
                vehicleService.placeGuide(planId, vehicleRowId, req, actor.accountId(), actor.isManagerOrAdmin())));
    }

    @DeleteMapping("/{vehicleRowId}/guide-placement")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<OperationVehicleResponse>> clearGuidePlacement(@PathVariable UUID planId,
            @PathVariable UUID vehicleRowId, Authentication authentication) {
        OperationPlanActor actor = actorResolver.resolve(authentication);
        return ResponseEntity.ok(ApiResponse.success("Guide cleared from vehicle",
                vehicleService.clearGuidePlacement(planId, vehicleRowId, actor.accountId(),
                        actor.isManagerOrAdmin())));
    }

    @PatchMapping("/{vehicleRowId}/tracker")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<OperationVehicleResponse>> assignTracker(@PathVariable UUID planId,
            @PathVariable UUID vehicleRowId, @RequestBody AssignVehicleTrackerRequest req,
            Authentication authentication) {
        OperationPlanActor actor = actorResolver.resolve(authentication);
        return ResponseEntity.ok(ApiResponse.success("Tracker assigned",
                vehicleService.assignTracker(planId, vehicleRowId, req, actor.accountId(),
                        actor.isManagerOrAdmin())));
    }
}
