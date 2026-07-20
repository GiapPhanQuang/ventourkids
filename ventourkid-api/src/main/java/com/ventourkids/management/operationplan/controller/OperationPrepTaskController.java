package com.ventourkids.management.operationplan.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.management.operationplan.dto.CreatePrepTaskRequest;
import com.ventourkids.management.operationplan.dto.OperationPrepTaskResponse;
import com.ventourkids.management.operationplan.dto.UpdatePrepTaskStatusRequest;
import com.ventourkids.management.operationplan.service.OperationPrepTaskService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Prep tasks (EDS-002 §7) — liệt kê/thêm MANUAL/đổi status. Không chặn bởi BR-36 (xem service). */
@RestController
@RequestMapping("/api/v1/operation-plans/{planId}/prep-tasks")
public class OperationPrepTaskController {

    private final OperationPrepTaskService prepTaskService;
    private final OperationPlanActorResolver actorResolver;

    public OperationPrepTaskController(OperationPrepTaskService prepTaskService,
            OperationPlanActorResolver actorResolver) {
        this.prepTaskService = prepTaskService;
        this.actorResolver = actorResolver;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('OPERATIONPLAN_VIEW')")
    public ResponseEntity<ApiResponse<List<OperationPrepTaskResponse>>> findAll(@PathVariable UUID planId) {
        return ResponseEntity.ok(ApiResponse.success("Prep tasks", prepTaskService.findByPlan(planId)));
    }

    @PostMapping
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<OperationPrepTaskResponse>> create(@PathVariable UUID planId,
            @Valid @RequestBody CreatePrepTaskRequest req, Authentication authentication) {
        OperationPlanActor actor = actorResolver.resolve(authentication);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Prep task created",
                prepTaskService.create(planId, req, actor.accountId())));
    }

    @PatchMapping("/{taskId}")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<OperationPrepTaskResponse>> updateStatus(@PathVariable UUID planId,
            @PathVariable UUID taskId, @Valid @RequestBody UpdatePrepTaskStatusRequest req,
            Authentication authentication) {
        OperationPlanActor actor = actorResolver.resolve(authentication);
        return ResponseEntity.ok(ApiResponse.success("Prep task status updated",
                prepTaskService.updateStatus(planId, taskId, req, actor.accountId())));
    }
}
