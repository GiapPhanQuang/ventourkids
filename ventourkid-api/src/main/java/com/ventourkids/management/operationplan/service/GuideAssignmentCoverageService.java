package com.ventourkids.management.operationplan.service;

import com.ventourkids.features.identity.entity.TourGuideProfile;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.management.operationplan.dto.GuideAssignmentCoverage;
import com.ventourkids.management.operationplan.dto.GuideAssignmentCoverage.LoadedVehicle;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRosterRepository;
import com.ventourkids.management.tourguide.entity.TourGuideStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Shared coverage for G11-guide READY gate and the guide-assignment board.
 * Loaded vehicle = has at least one ACTIVE student on {@code operation_vehicle_rosters}.
 */
@Service
public class GuideAssignmentCoverageService {

    private final OperationVehicleRepository vehicleRepository;
    private final OperationVehicleRosterRepository vehicleRosterRepository;
    private final BookingRosterStudentRepository bookingRosterStudentRepository;
    private final TourGuideProfileRepository tourGuideProfileRepository;

    public GuideAssignmentCoverageService(
            OperationVehicleRepository vehicleRepository,
            OperationVehicleRosterRepository vehicleRosterRepository,
            BookingRosterStudentRepository bookingRosterStudentRepository,
            TourGuideProfileRepository tourGuideProfileRepository) {
        this.vehicleRepository = vehicleRepository;
        this.vehicleRosterRepository = vehicleRosterRepository;
        this.bookingRosterStudentRepository = bookingRosterStudentRepository;
        this.tourGuideProfileRepository = tourGuideProfileRepository;
    }

    @Transactional(readOnly = true)
    public GuideAssignmentCoverage evaluate(OperationPlan plan) {
        long activeStudents = bookingRosterStudentRepository.countByOperationPlan_IdAndRosterStatus(
                plan.getId(), RosterStatus.ACTIVE);
        if (activeStudents == 0) {
            return new GuideAssignmentCoverage(
                    0, 0, 0, List.of(), List.of(),
                    List.of("Chưa có học sinh ACTIVE để kiểm tra hướng dẫn viên."));
        }

        List<OperationVehicle> vehicles =
                vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(plan.getId());
        List<LoadedVehicle> loaded = new ArrayList<>();
        List<UUID> missingIds = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        long assigned = 0;

        for (OperationVehicle vehicle : vehicles) {
            long studentCount =
                    vehicleRosterRepository.countByOperationVehicleIdAndActiveTrue(vehicle.getId());
            if (studentCount == 0) {
                continue;
            }
            boolean coverageOk = false;
            String problem = null;
            if (vehicle.getTourGuideProfileId() == null) {
                problem = "Xe \"" + vehicle.getVehicleType() + "\" chưa được gán hướng dẫn viên.";
                problems.add(problem);
                missingIds.add(vehicle.getId());
            } else {
                TourGuideProfile guide = tourGuideProfileRepository
                        .findById(vehicle.getTourGuideProfileId()).orElse(null);
                if (guide == null || guide.getStatus() != TourGuideStatus.ACTIVE) {
                    problem = "Hướng dẫn viên của xe \"" + vehicle.getVehicleType()
                            + "\" không còn hoạt động.";
                    problems.add(problem);
                    missingIds.add(vehicle.getId());
                } else {
                    coverageOk = true;
                    assigned++;
                }
            }
            loaded.add(new LoadedVehicle(
                    vehicle.getId(),
                    vehicle.getVehicleType(),
                    vehicle.getExternalLabel(),
                    vehicle.getPlateNumber(),
                    studentCount,
                    vehicle.getTourGuideProfileId(),
                    coverageOk,
                    problem));
        }

        if (loaded.isEmpty()) {
            return new GuideAssignmentCoverage(
                    0, 0, 0, List.of(), List.of(),
                    List.of("Chưa có xe nào được xếp học sinh để kiểm tra hướng dẫn viên."));
        }

        return new GuideAssignmentCoverage(
                loaded.size(),
                assigned,
                missingIds.size(),
                List.copyOf(missingIds),
                List.copyOf(loaded),
                List.copyOf(problems));
    }
}
