package com.ventourkids.management.destination.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.management.destination.dto.CreateDestinationRequest;
import com.ventourkids.management.destination.dto.DestinationDuplicateCheckRequest;
import com.ventourkids.management.destination.dto.DestinationResponse;
import com.ventourkids.management.destination.dto.UpdateDestinationRequest;
import com.ventourkids.management.destination.entity.DestinationStatus;
import com.ventourkids.management.destination.service.DestinationDedupeService.DestinationDuplicateMatch;
import com.ventourkids.management.destination.service.DestinationService;
import jakarta.validation.Valid;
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
 * Destination partner management endpoints (KTBMS-DESTINATION-EDS-001 §9.1).
 *
 * <p>Authorization is permission-based ({@code hasAuthority}) per ADR-05 —
 * never {@code hasRole}. No DELETE endpoint exists by design (soft state via
 * activate/deactivate, ADR-06).</p>
 */
@RestController
@RequestMapping("/api/v1/destinations")
public class DestinationController {

    private final DestinationService destinationService;

    public DestinationController(DestinationService destinationService) {
        this.destinationService = destinationService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('DESTINATION_MANAGE')")
    public ResponseEntity<ApiResponse<DestinationResponse>> create(@Valid @RequestBody CreateDestinationRequest req,
            Authentication authentication) {
        DestinationResponse response = destinationService.create(req, actorAccountId(authentication));
        return ResponseEntity.status(201).body(ApiResponse.success("Destination created successfully", response));
    }

    @PostMapping("/duplicates")
    @PreAuthorize("hasAuthority('DESTINATION_MANAGE')")
    public ResponseEntity<ApiResponse<List<DestinationDuplicateMatch>>> checkDuplicates(
            @RequestBody DestinationDuplicateCheckRequest req) {
        List<DestinationDuplicateMatch> matches = destinationService.checkDuplicates(
                req.toCandidate(), req.getExcludeDestinationId());
        return ResponseEntity.ok(ApiResponse.success("Destination duplicate check completed", matches));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('DESTINATION_VIEW')")
    public ResponseEntity<ApiResponse<List<DestinationResponse>>> findAll(
            @RequestParam(required = false) DestinationStatus status,
            @RequestParam(required = false) String keyword) {
        List<DestinationResponse> response = destinationService.findAll(status, keyword);
        return ResponseEntity.ok(ApiResponse.success("Destinations retrieved successfully", response));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('DESTINATION_VIEW')")
    public ResponseEntity<ApiResponse<DestinationResponse>> findById(@PathVariable UUID id) {
        DestinationResponse response = destinationService.findById(id);
        return ResponseEntity.ok(ApiResponse.success("Destination retrieved successfully", response));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasAuthority('DESTINATION_MANAGE')")
    public ResponseEntity<ApiResponse<DestinationResponse>> update(@PathVariable UUID id,
            @Valid @RequestBody UpdateDestinationRequest req, Authentication authentication) {
        DestinationResponse response = destinationService.update(id, req, actorAccountId(authentication));
        return ResponseEntity.ok(ApiResponse.success("Destination updated successfully", response));
    }

    @PatchMapping("/{id}/activate")
    @PreAuthorize("hasAuthority('DESTINATION_MANAGE')")
    public ResponseEntity<ApiResponse<DestinationResponse>> activate(@PathVariable UUID id,
            Authentication authentication) {
        DestinationResponse response = destinationService.activate(id, actorAccountId(authentication));
        return ResponseEntity.ok(ApiResponse.success("Destination activated successfully", response));
    }

    @PatchMapping("/{id}/deactivate")
    @PreAuthorize("hasAuthority('DESTINATION_MANAGE')")
    public ResponseEntity<ApiResponse<DestinationResponse>> deactivate(@PathVariable UUID id,
            Authentication authentication) {
        DestinationResponse response = destinationService.deactivate(id, actorAccountId(authentication));
        return ResponseEntity.ok(ApiResponse.success("Destination deactivated successfully", response));
    }

    private UUID actorAccountId(Authentication authentication) {
        // JWT subject is the account id (see JwtAuthenticationFilter).
        return UUID.fromString(authentication.getName());
    }
}
