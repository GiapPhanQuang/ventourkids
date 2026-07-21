package com.ventourkids.management.transportsupplier.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.management.transportsupplier.dto.CreateVehicleTypeRequest;
import com.ventourkids.management.transportsupplier.dto.UpdateVehicleTypeRequest;
import com.ventourkids.management.transportsupplier.dto.VehicleTypeResponse;
import com.ventourkids.management.transportsupplier.service.VehicleTypeService;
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
@RequestMapping("/api/v1/vehicle-types")
public class VehicleTypeController {

    private final VehicleTypeService service;

    public VehicleTypeController(VehicleTypeService service) {
        this.service = service;
    }

    private static UUID actor(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('VEHICLE_MANAGE')")
    public ResponseEntity<ApiResponse<VehicleTypeResponse>> create(
            @Valid @RequestBody CreateVehicleTypeRequest req, Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Vehicle type created", service.create(req, actor(authentication))));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('VEHICLE_VIEW')")
    public ResponseEntity<ApiResponse<List<VehicleTypeResponse>>> findAll(
            @RequestParam(required = false) String keyword) {
        return ResponseEntity.ok(ApiResponse.success("Vehicle types", service.findAll(keyword)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('VEHICLE_VIEW')")
    public ResponseEntity<ApiResponse<VehicleTypeResponse>> findById(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success("Vehicle type detail", service.findById(id)));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasAuthority('VEHICLE_MANAGE')")
    public ResponseEntity<ApiResponse<VehicleTypeResponse>> update(
            @PathVariable UUID id, @Valid @RequestBody UpdateVehicleTypeRequest req, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Vehicle type updated",
                service.update(id, req, actor(authentication))));
    }
}
