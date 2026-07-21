package com.ventourkids.features.tracking.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.tracking.service.OperationTrackingPolicyService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tracking/operations/{operationPlanId}/policy")
@RequiredArgsConstructor
public class OperationTrackingPolicyController {

    private final OperationTrackingPolicyService operationTrackingPolicyService;

    @GetMapping
    public ApiResponse<String> getPolicy(@PathVariable UUID operationPlanId) {
        return ApiResponse.success("Tracking policy",
                operationTrackingPolicyService.getTrackingPolicyJson(operationPlanId));
    }

    @PutMapping
    public ApiResponse<Void> updatePolicy(
            @PathVariable UUID operationPlanId,
            @RequestBody Map<String, Object> policy) {
        try {
            String json = new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(policy);
            operationTrackingPolicyService.updateTrackingPolicyJson(operationPlanId, json);
            return ApiResponse.success("Tracking policy updated");
        } catch (Exception exception) {
            throw new IllegalArgumentException("Invalid tracking policy payload", exception);
        }
    }
}
