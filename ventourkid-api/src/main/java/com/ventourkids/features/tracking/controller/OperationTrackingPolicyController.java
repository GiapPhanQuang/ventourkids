package com.ventourkids.features.tracking.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.tracking.dto.OperationTrackingPolicyDto;
import com.ventourkids.features.tracking.dto.UpdateTrackingPolicyRequest;
import com.ventourkids.features.tracking.service.OperationTrackingPolicyService;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tracking/operations/{operationPlanId}/policy")
public class OperationTrackingPolicyController {
    private final OperationTrackingPolicyService policyService;

    public OperationTrackingPolicyController(OperationTrackingPolicyService policyService) {
        this.policyService = policyService;
    }

    @GetMapping
    public ApiResponse<OperationTrackingPolicyDto> get(
            @PathVariable UUID operationPlanId,
            Authentication authentication) {
        return ApiResponse.success("Operation tracking policy", policyService.get(operationPlanId, authentication));
    }

    @PutMapping
    public ApiResponse<OperationTrackingPolicyDto> update(
            @PathVariable UUID operationPlanId,
            @Valid @RequestBody UpdateTrackingPolicyRequest request,
            Authentication authentication) {
        return ApiResponse.success("Operation tracking policy updated",
                policyService.update(operationPlanId, request, authentication));
    }
}
