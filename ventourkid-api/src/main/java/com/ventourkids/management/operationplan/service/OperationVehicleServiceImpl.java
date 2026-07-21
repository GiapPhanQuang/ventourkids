package com.ventourkids.management.operationplan.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.management.operationplan.dto.CreateOperationVehicleRequest;
import com.ventourkids.management.operationplan.dto.LinkVehicleRequest;
import com.ventourkids.management.operationplan.dto.OperationVehicleResponse;
import com.ventourkids.management.operationplan.dto.UpdateOperationVehicleRequest;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import com.ventourkids.management.transportsupplier.entity.Vehicle;
import com.ventourkids.management.transportsupplier.entity.VehicleStatus;
import com.ventourkids.management.transportsupplier.repository.VehicleRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class OperationVehicleServiceImpl implements OperationVehicleService {

    private static final Set<OperationPlanStatus> LOCKED_STATUSES = EnumSet.of(
            OperationPlanStatus.READY, OperationPlanStatus.IN_PROGRESS,
            OperationPlanStatus.COMPLETED, OperationPlanStatus.CANCELLED);

    private final OperationVehicleRepository vehicleRepository;
    private final OperationPlanRepository planRepository;
    private final VehicleRepository registryVehicleRepository;

    public OperationVehicleServiceImpl(OperationVehicleRepository vehicleRepository,
            OperationPlanRepository planRepository, VehicleRepository registryVehicleRepository) {
        this.vehicleRepository = vehicleRepository;
        this.planRepository = planRepository;
        this.registryVehicleRepository = registryVehicleRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OperationVehicleResponse> findByPlan(UUID planId) {
        return vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(planId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public OperationVehicleResponse create(UUID planId, CreateOperationVehicleRequest req, UUID actorAccountId,
            boolean actorIsManagerOrAdmin) {
        requireNotLocked(getPlanOrThrow(planId), actorIsManagerOrAdmin);
        OperationVehicle vehicle = new OperationVehicle();
        vehicle.setOperationPlanId(planId);
        vehicle.setVehicleType(req.getVehicleType().trim());
        vehicle.setSeatCapacity(req.getSeatCapacity());
        return toResponse(vehicleRepository.save(vehicle));
    }

    @Override
    @Transactional
    public OperationVehicleResponse update(UUID planId, UUID vehicleRowId, UpdateOperationVehicleRequest req,
            UUID actorAccountId, boolean actorIsManagerOrAdmin) {
        requireNotLocked(getPlanOrThrow(planId), actorIsManagerOrAdmin);
        OperationVehicle vehicle = getVehicleOrThrow(planId, vehicleRowId);
        if (req.getSeatCapacity() != null) {
            vehicle.setSeatCapacity(req.getSeatCapacity());
        }
        if (req.getPlateNumber() != null) {
            vehicle.setPlateNumber(req.getPlateNumber().trim());
        }
        if (req.getDriverName() != null) {
            vehicle.setDriverName(req.getDriverName().trim());
        }
        if (req.getDriverPhone() != null) {
            vehicle.setDriverPhone(req.getDriverPhone().trim());
        }
        return toResponse(vehicleRepository.save(vehicle));
    }

    @Override
    @Transactional
    public void delete(UUID planId, UUID vehicleRowId, UUID actorAccountId, boolean actorIsManagerOrAdmin) {
        requireNotLocked(getPlanOrThrow(planId), actorIsManagerOrAdmin);
        vehicleRepository.delete(getVehicleOrThrow(planId, vehicleRowId));
    }

    @Override
    @Transactional
    public OperationVehicleResponse link(UUID planId, UUID vehicleRowId, LinkVehicleRequest req,
            UUID actorAccountId, boolean actorIsManagerOrAdmin) {
        requireNotLocked(getPlanOrThrow(planId), actorIsManagerOrAdmin);
        OperationVehicle vehicle = getVehicleOrThrow(planId, vehicleRowId);
        Vehicle registryVehicle = registryVehicleRepository.findById(req.getVehicleId())
                .orElseThrow(() -> new AppException("VHC_VEHICLE_NOT_FOUND",
                        "Vehicle not found", HttpStatus.NOT_FOUND));
        if (registryVehicle.getStatus() != VehicleStatus.ACTIVE) {
            throw new AppException("VHC_VEHICLE_NOT_ACTIVE",
                    "Cannot link an inactive vehicle", HttpStatus.UNPROCESSABLE_ENTITY);
        }
        vehicle.setVehicleId(registryVehicle.getId());
        vehicle.setPlateNumber(registryVehicle.getPlateNumber());
        vehicle.setSeatCapacity(registryVehicle.getVehicleType().getCapacity());
        return toResponse(vehicleRepository.save(vehicle));
    }

    private void requireNotLocked(OperationPlan plan, boolean actorIsManagerOrAdmin) {
        if (LOCKED_STATUSES.contains(plan.getStatus()) && !actorIsManagerOrAdmin) {
            throw new AppException("OPPLAN_LOCKED_CHANGE_FORBIDDEN",
                    "Operation plan is locked — only a Tour Manager/Admin may change it now (BR-36)",
                    HttpStatus.CONFLICT);
        }
    }

    private OperationVehicle getVehicleOrThrow(UUID planId, UUID vehicleRowId) {
        OperationVehicle vehicle = vehicleRepository.findById(vehicleRowId)
                .orElseThrow(() -> new AppException("OPPLAN_VEHICLE_NOT_FOUND",
                        "Operation vehicle not found", HttpStatus.NOT_FOUND));
        if (!vehicle.getOperationPlanId().equals(planId)) {
            throw new AppException("OPPLAN_VEHICLE_NOT_FOUND",
                    "Operation vehicle does not belong to this plan", HttpStatus.NOT_FOUND);
        }
        return vehicle;
    }

    private OperationPlan getPlanOrThrow(UUID planId) {
        return planRepository.findById(planId)
                .orElseThrow(() -> new AppException("OPPLAN_NOT_FOUND",
                        "Operation plan not found", HttpStatus.NOT_FOUND));
    }

    private OperationVehicleResponse toResponse(OperationVehicle v) {
        return new OperationVehicleResponse(v.getId(), v.getVehicleType(), v.getVehicleId(), v.getSeatCapacity(),
                v.getPlateNumber(), v.getDriverName(), v.getDriverPhone(), v.getCreatedAt(), v.getUpdatedAt());
    }
}
