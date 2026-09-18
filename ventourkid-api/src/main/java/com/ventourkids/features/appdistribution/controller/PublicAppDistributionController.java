package com.ventourkids.features.appdistribution.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.appdistribution.dto.AppDistributionResponse;
import com.ventourkids.features.appdistribution.service.AppDistributionPolicyService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/public/app-distribution")
@RequiredArgsConstructor
public class PublicAppDistributionController {
    private final AppDistributionPolicyService appDistributionPolicyService;

    @GetMapping
    public ApiResponse<AppDistributionResponse> getConfiguration() {
        return ApiResponse.success("App distribution configuration retrieved",
                appDistributionPolicyService.publicConfiguration());
    }
}
