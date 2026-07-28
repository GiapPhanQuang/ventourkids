package com.ventourkids.management.tourguide.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.management.tourguide.dto.QuickAddTourGuideRequest;
import com.ventourkids.management.tourguide.dto.RegisterTourGuideRequest;
import com.ventourkids.management.tourguide.dto.TourGuideResponse;
import com.ventourkids.management.tourguide.dto.UnregisteredAccountResponse;
import com.ventourkids.management.tourguide.dto.UpdateTourGuideRequest;
import com.ventourkids.management.tourguide.entity.TourGuideStatus;
import com.ventourkids.management.tourguide.service.TourGuideService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Tour Guide registry (KTBMS-RESOURCE-EDS-001). Permission-based (ADR-RESOURCE-00).
 * Không DELETE — deactivate là soft state.
 */
@RestController
@RequestMapping("/api/v1/tour-guides")
public class TourGuideController {

    private final TourGuideService tourGuideService;

    public TourGuideController(TourGuideService tourGuideService) {
        this.tourGuideService = tourGuideService;
    }

    private static UUID actor(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('TOURGUIDE_MANAGE')")
    public ResponseEntity<ApiResponse<TourGuideResponse>> register(
            @Valid @RequestBody RegisterTourGuideRequest req, Authentication authentication) {
        TourGuideResponse data = tourGuideService.register(req, actor(authentication));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Tour guide registered successfully", data));
    }

    @PostMapping("/quick-add")
    @PreAuthorize("hasAuthority('TOURGUIDE_MANAGE')")
    public ResponseEntity<ApiResponse<TourGuideResponse>> quickAdd(
            @Valid @RequestBody QuickAddTourGuideRequest req, Authentication authentication) {
        TourGuideResponse data = tourGuideService.quickAdd(req, actor(authentication));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Tour guide added", data));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('TOURGUIDE_VIEW')")
    public ResponseEntity<ApiResponse<List<TourGuideResponse>>> findAll(
            @RequestParam(required = false) TourGuideStatus status,
            @RequestParam(required = false) String keyword) {
        return ResponseEntity.ok(ApiResponse.success("Tour guides", tourGuideService.findAll(status, keyword)));
    }

    @GetMapping("/unregistered-accounts")
    @PreAuthorize("hasAuthority('TOURGUIDE_MANAGE')")
    public ResponseEntity<ApiResponse<List<UnregisteredAccountResponse>>> findUnregistered() {
        return ResponseEntity.ok(ApiResponse.success("Unregistered tour-guide accounts",
                tourGuideService.findUnregisteredAccounts()));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('TOURGUIDE_VIEW')")
    public ResponseEntity<ApiResponse<TourGuideResponse>> findById(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success("Tour guide detail", tourGuideService.findById(id)));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasAuthority('TOURGUIDE_MANAGE')")
    public ResponseEntity<ApiResponse<TourGuideResponse>> update(
            @PathVariable UUID id, @Valid @RequestBody UpdateTourGuideRequest req, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Tour guide updated",
                tourGuideService.update(id, req, actor(authentication))));
    }

    @PatchMapping("/{id}/activate")
    @PreAuthorize("hasAuthority('TOURGUIDE_MANAGE')")
    public ResponseEntity<ApiResponse<TourGuideResponse>> activate(
            @PathVariable UUID id, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Tour guide activated",
                tourGuideService.activate(id, actor(authentication))));
    }

    @PatchMapping("/{id}/deactivate")
    @PreAuthorize("hasAuthority('TOURGUIDE_MANAGE')")
    public ResponseEntity<ApiResponse<TourGuideResponse>> deactivate(
            @PathVariable UUID id, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Tour guide deactivated",
                tourGuideService.deactivate(id, actor(authentication))));
    }
}
