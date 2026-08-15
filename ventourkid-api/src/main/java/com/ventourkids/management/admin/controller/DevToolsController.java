package com.ventourkids.management.admin.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.management.admin.dto.CompletedPlanOptionResponse;
import com.ventourkids.management.admin.dto.DeveloperModeResponse;
import com.ventourkids.management.admin.dto.ManualJobCatalogResponse;
import com.ventourkids.management.admin.dto.ManualJobRunResponse;
import com.ventourkids.management.admin.dto.UpdateDeveloperModeRequest;
import com.ventourkids.management.admin.service.DevManualJobService;
import com.ventourkids.management.admin.service.DeveloperModeService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/dev")
@PreAuthorize("hasAuthority('DATA_RETENTION_MANAGE')")
public class DevToolsController {

    private final DeveloperModeService developerModeService;
    private final DevManualJobService devManualJobService;

    public DevToolsController(
            DeveloperModeService developerModeService,
            DevManualJobService devManualJobService) {
        this.developerModeService = developerModeService;
        this.devManualJobService = devManualJobService;
    }

    @GetMapping("/mode")
    public ApiResponse<DeveloperModeResponse> getMode() {
        return ApiResponse.success("Developer mode retrieved", developerModeService.getMode());
    }

    @PutMapping("/mode")
    public ApiResponse<DeveloperModeResponse> setMode(
            Authentication authentication,
            @Valid @RequestBody UpdateDeveloperModeRequest request) {
        return ApiResponse.success(
                "Developer mode updated",
                developerModeService.setEnabled(actorId(authentication), Boolean.TRUE.equals(request.enabled())));
    }

    @GetMapping("/manual-jobs")
    public ApiResponse<ManualJobCatalogResponse> listJobs() {
        return ApiResponse.success("Manual jobs catalog retrieved", devManualJobService.catalog());
    }

    @GetMapping("/completed-plans")
    public ApiResponse<List<CompletedPlanOptionResponse>> listCompletedPlans() {
        return ApiResponse.success(
                "Completed operation plans retrieved",
                devManualJobService.listCompletedPlans());
    }

    @PostMapping("/manual-jobs/run-all")
    public ApiResponse<List<ManualJobRunResponse>> runAll(
            Authentication authentication,
            @RequestParam(required = false) UUID operationPlanId) {
        return ApiResponse.success(
                "All manual jobs finished",
                devManualJobService.runAllJobs(actorId(authentication), operationPlanId));
    }

    @PostMapping("/manual-jobs/{jobKey}")
    public ApiResponse<ManualJobRunResponse> runJob(
            Authentication authentication,
            @PathVariable String jobKey,
            @RequestParam(required = false) UUID operationPlanId) {
        return ApiResponse.success(
                "Manual job finished",
                devManualJobService.run(actorId(authentication), jobKey, operationPlanId));
    }

    private UUID actorId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}
