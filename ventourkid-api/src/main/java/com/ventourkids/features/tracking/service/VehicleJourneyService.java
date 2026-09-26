package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.dto.OpsDto.*;
import com.ventourkids.features.tracking.entity.VehicleJourney;
import com.ventourkids.features.tracking.repository.VehicleJourneyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class VehicleJourneyService {

    private final VehicleJourneyRepository vehicleJourneyRepository;

    @Transactional
    public VehicleJourney startJourney(StartJourneyRequest request, UUID actorAccountId) {
        LocalDate serviceDate = request.getServiceDate() != null ? request.getServiceDate() : LocalDate.now();

        VehicleJourney journey = VehicleJourney.builder()
                .operationPlanId(request.getOperationPlanId())
                .operationVehicleId(request.getOperationVehicleId())
                .serviceDate(serviceDate)
                .status("IN_TRANSIT")
                .departedAt(Instant.now())
                .startedByAccountId(actorAccountId)
                .build();

        return vehicleJourneyRepository.save(journey);
    }

    @Transactional
    public VehicleJourney updateJourneyStatus(UUID journeyId, String newStatus, UUID actorAccountId) {
        VehicleJourney journey = vehicleJourneyRepository.findById(journeyId)
                .orElseThrow(() -> new IllegalArgumentException("Journey not found: " + journeyId));

        journey.setStatus(newStatus);
        if ("ARRIVED".equalsIgnoreCase(newStatus)) {
            journey.setArrivedAt(Instant.now());
        } else if ("COMPLETED".equalsIgnoreCase(newStatus)) {
            journey.setCompletedAt(Instant.now());
            journey.setCompletedByAccountId(actorAccountId);
        }

        return vehicleJourneyRepository.save(journey);
    }

    public List<VehicleJourney> getJourneysByPlan(UUID operationPlanId) {
        return vehicleJourneyRepository.findByOperationPlanId(operationPlanId);
    }

    @Transactional
    public VehicleJourney markArrival(UUID operationPlanId, UUID operationVehicleId, UUID actorAccountId) {
        VehicleJourney journey = vehicleJourneyRepository.findByOperationVehicleId(operationVehicleId).stream()
                .filter(item -> operationPlanId.equals(item.getOperationPlanId()))
                .filter(item -> !"COMPLETED".equalsIgnoreCase(item.getStatus())
                        && !"CANCELLED".equalsIgnoreCase(item.getStatus()))
                .findFirst()
                .orElseGet(() -> startJourney(StartJourneyRequest.builder()
                        .operationPlanId(operationPlanId)
                        .operationVehicleId(operationVehicleId)
                        .serviceDate(LocalDate.now())
                        .build(), actorAccountId));
        return updateJourneyStatus(journey.getId(), "ARRIVED", actorAccountId);
    }

    @Transactional
    public void completeOpenJourneys(UUID operationPlanId, UUID actorAccountId, Instant completedAt) {
        Instant at = completedAt != null ? completedAt : Instant.now();
        for (VehicleJourney journey : vehicleJourneyRepository.findByOperationPlanId(operationPlanId)) {
            if ("COMPLETED".equalsIgnoreCase(journey.getStatus())
                    || "CANCELLED".equalsIgnoreCase(journey.getStatus())) {
                continue;
            }
            journey.setStatus("COMPLETED");
            if (journey.getArrivedAt() == null) {
                journey.setArrivedAt(at);
            }
            journey.setCompletedAt(at);
            journey.setCompletedByAccountId(actorAccountId);
            vehicleJourneyRepository.save(journey);
        }
    }
}
