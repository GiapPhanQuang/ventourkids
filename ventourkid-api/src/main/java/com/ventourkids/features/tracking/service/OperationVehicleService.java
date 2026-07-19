package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.features.tracking.dto.OperationVehicleDto;
import com.ventourkids.features.tracking.dto.OperationVehicleRequest;
import com.ventourkids.features.tracking.dto.VehicleRosterAssignmentDto;
import com.ventourkids.features.tracking.entity.OperationVehicle;
import com.ventourkids.features.tracking.entity.OperationVehicleRoster;
import com.ventourkids.features.tracking.repository.OperationVehicleRepository;
import com.ventourkids.features.tracking.repository.OperationVehicleRosterRepository;
import com.ventourkids.features.tracking.repository.TrackingOperationAccessRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class OperationVehicleService {
    private final OperationVehicleRepository vehicleRepository;
    private final OperationVehicleRosterRepository rosterRepository;
    private final BookingRosterStudentRepository studentRepository;
    private final TrackingOperationAccessRepository accessRepository;

    public OperationVehicleService(
            OperationVehicleRepository vehicleRepository,
            OperationVehicleRosterRepository rosterRepository,
            BookingRosterStudentRepository studentRepository,
            TrackingOperationAccessRepository accessRepository) {
        this.vehicleRepository = vehicleRepository;
        this.rosterRepository = rosterRepository;
        this.studentRepository = studentRepository;
        this.accessRepository = accessRepository;
    }

    @Transactional(readOnly = true)
    public List<OperationVehicleDto> list(UUID operationPlanId, Authentication authentication) {
        TrackingPrincipal principal = requireOperationAccess(operationPlanId, authentication);
        Set<UUID> visible = accessRepository.visibleOperationVehicleIds(principal, operationPlanId);
        return vehicleRepository.findByOperationPlanIdAndStatusOrderByVehicleCode(operationPlanId, "ACTIVE").stream()
                .filter(vehicle -> visible.contains(vehicle.getId()))
                .map(vehicle -> OperationVehicleDto.from(vehicle,
                        rosterRepository.countByOperationVehicleIdAndActiveTrue(vehicle.getId())))
                .toList();
    }

    @Transactional
    public OperationVehicleDto create(
            UUID operationPlanId,
            OperationVehicleRequest request,
            Authentication authentication) {
        requireOperator(operationPlanId, authentication);
        OperationVehicle vehicle = new OperationVehicle();
        vehicle.setOperationPlanId(operationPlanId);
        vehicle.setVehicleCode(request.vehicleCode().trim());
        vehicle.setPlateNumber(trim(request.plateNumber()));
        vehicle.setVehicleType(request.vehicleType().trim());
        vehicle.setCapacity(request.capacity());
        try {
            return OperationVehicleDto.from(vehicleRepository.saveAndFlush(vehicle), 0);
        } catch (DataIntegrityViolationException exception) {
            throw new AppException("TRK_VEHICLE_CODE_DUPLICATE",
                    "Vehicle code already exists in this operation", HttpStatus.CONFLICT);
        }
    }

    @Transactional(readOnly = true)
    public List<VehicleRosterAssignmentDto> roster(
            UUID operationPlanId,
            UUID vehicleId,
            Authentication authentication) {
        TrackingPrincipal principal = requireOperationAccess(operationPlanId, authentication);
        if (principal.hasRole("PARENT")) {
            throw denied("Parent accounts cannot view the vehicle roster");
        }
        requireVehicle(operationPlanId, vehicleId);
        return rosterRepository.findByOperationVehicleIdAndActiveTrueOrderByAssignedAt(vehicleId)
                .stream().map(VehicleRosterAssignmentDto::from).toList();
    }

    @Transactional
    public VehicleRosterAssignmentDto assignStudent(
            UUID operationPlanId,
            UUID vehicleId,
            UUID rosterStudentId,
            Authentication authentication) {
        TrackingPrincipal operator = requireOperator(operationPlanId, authentication);
        OperationVehicle vehicle = requireVehicle(operationPlanId, vehicleId);
        var student = studentRepository.findById(rosterStudentId)
                .filter(value -> operationPlanId.equals(value.getOperationPlanId()))
                .filter(value -> value.getRosterStatus() == RosterStatus.ACTIVE)
                .orElseThrow(() -> new AppException("TRK_ROSTER_STUDENT_NOT_FOUND",
                        "Active roster student was not found in this operation", HttpStatus.NOT_FOUND));

        OperationVehicleRoster current = rosterRepository
                .findByRosterStudentIdAndOperationPlanIdAndActiveTrue(rosterStudentId, operationPlanId)
                .orElse(null);
        if (current != null && vehicleId.equals(current.getOperationVehicleId())) {
            return VehicleRosterAssignmentDto.from(current);
        }
        long currentCount = rosterRepository.countByOperationVehicleIdAndActiveTrue(vehicleId);
        if (vehicle.getCapacity() != null && currentCount >= vehicle.getCapacity()) {
            throw new AppException("TRK_VEHICLE_CAPACITY_EXCEEDED",
                    "Vehicle roster is already at capacity", HttpStatus.CONFLICT);
        }
        if (current != null) {
            current.setActive(false);
            current.setUnassignedAt(Instant.now());
            rosterRepository.save(current);
        }
        OperationVehicleRoster assignment = new OperationVehicleRoster();
        assignment.setOperationPlanId(operationPlanId);
        assignment.setOperationVehicleId(vehicleId);
        assignment.setRosterStudentId(student.getId());
        assignment.setAssignedByAccountId(operator.accountId());
        return VehicleRosterAssignmentDto.from(rosterRepository.save(assignment));
    }

    @Transactional
    public void unassignStudent(
            UUID operationPlanId,
            UUID vehicleId,
            UUID rosterStudentId,
            Authentication authentication) {
        requireOperator(operationPlanId, authentication);
        OperationVehicleRoster assignment = rosterRepository
                .findByRosterStudentIdAndOperationPlanIdAndActiveTrue(rosterStudentId, operationPlanId)
                .filter(value -> vehicleId.equals(value.getOperationVehicleId()))
                .orElseThrow(() -> new AppException("TRK_VEHICLE_ROSTER_NOT_FOUND",
                        "Vehicle roster assignment was not found", HttpStatus.NOT_FOUND));
        assignment.setActive(false);
        assignment.setUnassignedAt(Instant.now());
        rosterRepository.save(assignment);
    }

    private TrackingPrincipal requireOperationAccess(UUID operationPlanId, Authentication authentication) {
        TrackingPrincipal principal = TrackingPrincipal.from(authentication)
                .orElseThrow(() -> denied("Tracking scope denied"));
        if (!accessRepository.hasOperationAccess(principal, operationPlanId)) {
            throw denied("Account is not assigned to this operation");
        }
        return principal;
    }

    private TrackingPrincipal requireOperator(UUID operationPlanId, Authentication authentication) {
        TrackingPrincipal principal = TrackingPrincipal.from(authentication)
                .filter(value -> value.hasRole("TOUR_OPERATOR_STAFF"))
                .orElseThrow(() -> denied("Tour operator role is required"));
        if (!accessRepository.hasActiveStaffDuty(principal.accountId(), operationPlanId, "TOUR_OPERATOR_STAFF")) {
            throw denied("Tour operator is not assigned to this operation");
        }
        return principal;
    }

    private OperationVehicle requireVehicle(UUID operationPlanId, UUID vehicleId) {
        return vehicleRepository.findByIdAndOperationPlanId(vehicleId, operationPlanId)
                .filter(value -> "ACTIVE".equals(value.getStatus()))
                .orElseThrow(() -> new AppException("TRK_OPERATION_VEHICLE_NOT_FOUND",
                        "Operation vehicle was not found", HttpStatus.NOT_FOUND));
    }

    private AppException denied(String message) {
        return new AppException(TrackingErrorCodes.LOCATION_SCOPE_DENIED, message, HttpStatus.FORBIDDEN);
    }

    private String trim(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
