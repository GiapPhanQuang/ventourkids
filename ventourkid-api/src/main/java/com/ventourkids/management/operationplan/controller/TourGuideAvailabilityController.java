package com.ventourkids.management.operationplan.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.management.operationplan.dto.TourGuideAvailabilityResponse;
import com.ventourkids.management.operationplan.service.TourGuideAvailabilityService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Plan-scoped tour-guide search with busy/overlap flags for Ops assignment UI.
 */
@RestController
@RequestMapping("/api/v1/operation-plans/{planId}/tour-guide-availability")
public class TourGuideAvailabilityController {

    private final TourGuideAvailabilityService availabilityService;

    public TourGuideAvailabilityController(TourGuideAvailabilityService availabilityService) {
        this.availabilityService = availabilityService;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_VIEW', 'TOURGUIDE_VIEW')")
    public ResponseEntity<ApiResponse<List<TourGuideAvailabilityResponse>>> search(
            @PathVariable UUID planId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false, defaultValue = "SEARCH") String intent) {
        return ResponseEntity.ok(ApiResponse.success(
                "Tour guide availability",
                availabilityService.searchForPlan(planId, keyword, intent)));
    }
}
