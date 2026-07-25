package com.ventourkids.features.tracking.controller;

import com.ventourkids.features.tracking.dto.OpsDto.*;
import com.ventourkids.features.tracking.entity.OperationVehicle;
import com.ventourkids.features.tracking.entity.OperationVehicleRoster;
import com.ventourkids.features.tracking.service.OperationVehicleService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController("trackingOperationVehicleController")
@RequestMapping("/api/v1/tracking/vehicles")
@RequiredArgsConstructor
public class OperationVehicleController {

    private final OperationVehicleService operationVehicleService;

    @PostMapping
    public ResponseEntity<OperationVehicle> createVehicle(@RequestBody CreateVehicleRequest request) {
        return ResponseEntity.ok(operationVehicleService.createOperationVehicle(request));
    }

    @GetMapping("/operations/{operationPlanId}")
    public ResponseEntity<List<OperationVehicle>> getVehicles(@PathVariable UUID operationPlanId) {
        return ResponseEntity.ok(operationVehicleService.getVehiclesByPlan(operationPlanId));
    }

    @PostMapping("/rosters")
    public ResponseEntity<OperationVehicleRoster> assignStudent(@RequestBody AssignStudentToVehicleRequest request) {
        return ResponseEntity.ok(operationVehicleService.assignStudentToVehicle(request));
    }

    @GetMapping("/{vehicleId}/rosters")
    public ResponseEntity<List<OperationVehicleRoster>> getRoster(@PathVariable UUID vehicleId) {
        return ResponseEntity.ok(operationVehicleService.getVehicleRoster(vehicleId));
    }
}
