package com.ventourkids.management.transportsupplier.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.management.transportsupplier.dto.CreateVehicleRequest;
import com.ventourkids.management.transportsupplier.dto.UpdateVehicleRequest;
import com.ventourkids.management.transportsupplier.dto.VehicleResponse;
import com.ventourkids.management.transportsupplier.entity.VehicleStatus;
import com.ventourkids.management.transportsupplier.service.VehicleService;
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

@RestController
@RequestMapping("/api/v1/vehicles")
public class VehicleController {

    private final VehicleService service;

    public VehicleController(VehicleService service) {
        this.service = service;
    }

    private static UUID actor(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('VEHICLE_MANAGE')")
    public ResponseEntity<ApiResponse<VehicleResponse>> create(
            @Valid @RequestBody CreateVehicleRequest req, Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Vehicle created", service.create(req, actor(authentication))));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('VEHICLE_VIEW')")
    public ResponseEntity<ApiResponse<List<VehicleResponse>>> findAll(
            @RequestParam(required = false) VehicleStatus status,
            @RequestParam(required = false) UUID providerId,
            @RequestParam(required = false) UUID vehicleTypeId,
            @RequestParam(required = false) String keyword) {
        return ResponseEntity.ok(ApiResponse.success("Vehicles",
                service.findAll(status, providerId, vehicleTypeId, keyword)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('VEHICLE_VIEW')")
    public ResponseEntity<ApiResponse<VehicleResponse>> findById(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success("Vehicle detail", service.findById(id)));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasAuthority('VEHICLE_MANAGE')")
    public ResponseEntity<ApiResponse<VehicleResponse>> update(
            @PathVariable UUID id, @Valid @RequestBody UpdateVehicleRequest req, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Vehicle updated",
                service.update(id, req, actor(authentication))));
    }

    @PatchMapping("/{id}/activate")
    @PreAuthorize("hasAuthority('VEHICLE_MANAGE')")
    public ResponseEntity<ApiResponse<VehicleResponse>> activate(
            @PathVariable UUID id, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Vehicle activated", service.activate(id, actor(authentication))));
    }

    @PatchMapping("/{id}/deactivate")
    @PreAuthorize("hasAuthority('VEHICLE_MANAGE')")
    public ResponseEntity<ApiResponse<VehicleResponse>> deactivate(
            @PathVariable UUID id, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Vehicle deactivated", service.deactivate(id, actor(authentication))));
    }
}
