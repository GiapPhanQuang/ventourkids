package com.ventourkids.features.tracking.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.tracking.dto.CheckpointConfirmationRequest;
import com.ventourkids.features.tracking.dto.CheckpointEventDto;
import com.ventourkids.features.tracking.dto.OperationCheckpointDto;
import com.ventourkids.features.tracking.dto.VehicleJourneyDto;
import com.ventourkids.features.tracking.service.VehicleJourneyService;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tracking/operations/{operationPlanId}")
public class VehicleJourneyController {
    private final VehicleJourneyService journeyService;

    public VehicleJourneyController(VehicleJourneyService journeyService) {
        this.journeyService = journeyService;
    }

    @GetMapping("/checkpoints")
    public ApiResponse<List<OperationCheckpointDto>> checkpoints(
            @PathVariable UUID operationPlanId,
            Authentication authentication) {
        return ApiResponse.success("Operation checkpoints",
                journeyService.checkpoints(operationPlanId, authentication));
    }

    @PostMapping("/vehicles/{vehicleId}/journeys/departure")
    public ApiResponse<VehicleJourneyDto> departure(
            @PathVariable UUID operationPlanId,
            @PathVariable UUID vehicleId,
            Authentication authentication) {
        return ApiResponse.success("Vehicle departure confirmed",
                journeyService.confirmDeparture(operationPlanId, vehicleId, authentication));
    }

    @PostMapping("/vehicles/{vehicleId}/journeys/arrival")
    public ApiResponse<VehicleJourneyDto> arrival(
            @PathVariable UUID operationPlanId,
            @PathVariable UUID vehicleId,
            Authentication authentication) {
        return ApiResponse.success("Vehicle arrival confirmed",
                journeyService.confirmArrival(operationPlanId, vehicleId, authentication));
    }

    @PostMapping("/journeys/{journeyId}/checkpoint-confirmations")
    public ApiResponse<CheckpointEventDto> checkpointConfirmation(
            @PathVariable UUID operationPlanId,
            @PathVariable UUID journeyId,
            @Valid @RequestBody CheckpointConfirmationRequest request,
            Authentication authentication) {
        return ApiResponse.success("Checkpoint state confirmed",
                journeyService.confirmCheckpoint(operationPlanId, journeyId, request, authentication));
    }
}
