package com.ventourkids.features.tracking.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.tracking.dto.OpsDto.StartJourneyRequest;
import com.ventourkids.features.tracking.entity.VehicleJourney;
import com.ventourkids.features.tracking.service.VehicleJourneyService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tracking")
@RequiredArgsConstructor
public class VehicleJourneyController {

    private final VehicleJourneyService vehicleJourneyService;

    @PostMapping("/journeys/start")
    public ApiResponse<VehicleJourney> startJourney(
            @RequestBody StartJourneyRequest request,
            Authentication authentication) {
        return ApiResponse.success("Journey started",
                vehicleJourneyService.startJourney(request, actorId(authentication)));
    }

    @PatchMapping("/journeys/{journeyId}/status")
    public ApiResponse<VehicleJourney> updateJourneyStatus(
            @PathVariable UUID journeyId,
            @RequestParam String status,
            Authentication authentication) {
        return ApiResponse.success("Journey updated",
                vehicleJourneyService.updateJourneyStatus(journeyId, status, actorId(authentication)));
    }

    @GetMapping("/journeys/operations/{operationPlanId}")
    public ApiResponse<List<VehicleJourney>> getJourneys(@PathVariable UUID operationPlanId) {
        return ApiResponse.success("Vehicle journeys",
                vehicleJourneyService.getJourneysByPlan(operationPlanId));
    }

    @PostMapping("/operations/{operationPlanId}/vehicles/{vehicleId}/journeys/departure")
    public ApiResponse<VehicleJourney> confirmDeparture(
            @PathVariable UUID operationPlanId,
            @PathVariable UUID vehicleId,
            Authentication authentication) {
        StartJourneyRequest request = StartJourneyRequest.builder()
                .operationPlanId(operationPlanId)
                .operationVehicleId(vehicleId)
                .serviceDate(LocalDate.now())
                .build();
        return ApiResponse.success("Departure confirmed",
                vehicleJourneyService.startJourney(request, actorId(authentication)));
    }

    @PostMapping("/operations/{operationPlanId}/vehicles/{vehicleId}/journeys/arrival")
    public ApiResponse<VehicleJourney> confirmArrival(
            @PathVariable UUID operationPlanId,
            @PathVariable UUID vehicleId,
            Authentication authentication) {
        return ApiResponse.success("Arrival confirmed",
                vehicleJourneyService.markArrival(operationPlanId, vehicleId, actorId(authentication)));
    }

    private UUID actorId(Authentication authentication) {
        return authentication == null ? null : UUID.fromString(authentication.getName());
    }
}
