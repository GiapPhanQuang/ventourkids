package com.ventourkids.features.tracking.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.tracking.dto.OperationVehicleDto;
import com.ventourkids.features.tracking.dto.OperationVehicleRequest;
import com.ventourkids.features.tracking.dto.VehicleRosterAssignmentDto;
import com.ventourkids.features.tracking.dto.VehicleRosterAssignmentRequest;
import com.ventourkids.features.tracking.service.OperationVehicleService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tracking/operations/{operationPlanId}/vehicles")
public class OperationVehicleController {
    private final OperationVehicleService vehicleService;

    public OperationVehicleController(OperationVehicleService vehicleService) {
        this.vehicleService = vehicleService;
    }

    @GetMapping
    public ApiResponse<List<OperationVehicleDto>> vehicles(
            @PathVariable UUID operationPlanId,
            Authentication authentication) {
        return ApiResponse.success("Operation vehicles", vehicleService.list(operationPlanId, authentication));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<OperationVehicleDto>> create(
            @PathVariable UUID operationPlanId,
            @Valid @RequestBody OperationVehicleRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(
                "Operation vehicle created", vehicleService.create(operationPlanId, request, authentication)));
    }

    @GetMapping("/{vehicleId}/roster")
    public ApiResponse<List<VehicleRosterAssignmentDto>> roster(
            @PathVariable UUID operationPlanId,
            @PathVariable UUID vehicleId,
            Authentication authentication) {
        return ApiResponse.success("Vehicle roster",
                vehicleService.roster(operationPlanId, vehicleId, authentication));
    }

    @PostMapping("/{vehicleId}/roster")
    public ApiResponse<VehicleRosterAssignmentDto> assignStudent(
            @PathVariable UUID operationPlanId,
            @PathVariable UUID vehicleId,
            @Valid @RequestBody VehicleRosterAssignmentRequest request,
            Authentication authentication) {
        return ApiResponse.success("Student assigned to vehicle",
                vehicleService.assignStudent(operationPlanId, vehicleId, request.rosterStudentId(), authentication));
    }

    @DeleteMapping("/{vehicleId}/roster/{rosterStudentId}")
    public ApiResponse<Void> unassignStudent(
            @PathVariable UUID operationPlanId,
            @PathVariable UUID vehicleId,
            @PathVariable UUID rosterStudentId,
            Authentication authentication) {
        vehicleService.unassignStudent(operationPlanId, vehicleId, rosterStudentId, authentication);
        return ApiResponse.success("Student unassigned from vehicle");
    }
}
