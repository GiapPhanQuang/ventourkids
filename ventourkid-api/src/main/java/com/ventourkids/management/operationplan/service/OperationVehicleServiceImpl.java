package com.ventourkids.management.operationplan.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.entity.TourGuideProfile;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.management.gpsdevice.entity.Tracker;
import com.ventourkids.management.gpsdevice.entity.TrackerStatus;
import com.ventourkids.management.gpsdevice.repository.TrackerRepository;
import com.ventourkids.management.operationplan.dto.AssignStudentVehicleRequest;
import com.ventourkids.management.operationplan.dto.AssignVehicleGuideRequest;
import com.ventourkids.management.operationplan.dto.AssignVehicleTrackerRequest;
import com.ventourkids.management.operationplan.dto.CreateOperationVehicleRequest;
import com.ventourkids.management.operationplan.dto.LinkVehicleRequest;
import com.ventourkids.management.operationplan.dto.OperationVehicleResponse;
import com.ventourkids.management.operationplan.dto.UpdateOperationVehicleRequest;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.entity.OperationVehicleRoster;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRosterRepository;
import com.ventourkids.management.transportsupplier.entity.Vehicle;
import com.ventourkids.management.transportsupplier.entity.VehicleStatus;
import com.ventourkids.management.transportsupplier.repository.VehicleRepository;
import com.ventourkids.management.tourguide.entity.TourGuideStatus;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class OperationVehicleServiceImpl implements OperationVehicleService {

    private static final Set<OperationPlanStatus> LOCKED_STATUSES = EnumSet.of(
            OperationPlanStatus.READY, OperationPlanStatus.IN_PROGRESS,
            OperationPlanStatus.COMPLETED, OperationPlanStatus.CANCELLED);

    private final OperationVehicleRepository vehicleRepository;
    private final OperationVehicleRosterRepository vehicleRosterRepository;
    private final OperationPlanRepository planRepository;
    private final VehicleRepository registryVehicleRepository;
    private final BookingRosterStudentRepository rosterStudentRepository;
    private final TourGuideProfileRepository tourGuideProfileRepository;
    private final TrackerRepository trackerRepository;

    public OperationVehicleServiceImpl(OperationVehicleRepository vehicleRepository,
            OperationVehicleRosterRepository vehicleRosterRepository,
            OperationPlanRepository planRepository,
            VehicleRepository registryVehicleRepository,
            BookingRosterStudentRepository rosterStudentRepository,
            TourGuideProfileRepository tourGuideProfileRepository,
            TrackerRepository trackerRepository) {
        this.vehicleRepository = vehicleRepository;
        this.vehicleRosterRepository = vehicleRosterRepository;
        this.planRepository = planRepository;
        this.registryVehicleRepository = registryVehicleRepository;
        this.rosterStudentRepository = rosterStudentRepository;
        this.tourGuideProfileRepository = tourGuideProfileRepository;
        this.trackerRepository = trackerRepository;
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
        vehicle.setSeatCapacity(registryVehicle.getSeatCapacity());
        return toResponse(vehicleRepository.save(vehicle));
    }

    @Override
    @Transactional
    public OperationVehicleResponse assignGuide(UUID planId, UUID vehicleRowId, AssignVehicleGuideRequest req,
            UUID actorAccountId, boolean actorIsManagerOrAdmin) {
        requireNotLocked(getPlanOrThrow(planId), actorIsManagerOrAdmin);
        OperationVehicle vehicle = getVehicleOrThrow(planId, vehicleRowId);
        if (req.getTourGuideProfileId() != null) {
            TourGuideProfile guide = tourGuideProfileRepository.findById(req.getTourGuideProfileId())
                    .orElseThrow(() -> new AppException("TGD_GUIDE_NOT_FOUND",
                            "Tour guide not found", HttpStatus.NOT_FOUND));
            if (guide.getStatus() != TourGuideStatus.ACTIVE) {
                throw new AppException("TGD_GUIDE_NOT_ACTIVE",
                        "Cannot assign an inactive tour guide", HttpStatus.UNPROCESSABLE_ENTITY);
            }
        }
        vehicle.setTourGuideProfileId(req.getTourGuideProfileId());
        return toResponse(vehicleRepository.save(vehicle));
    }

    @Override
    @Transactional
    public OperationVehicleResponse assignTracker(UUID planId, UUID vehicleRowId, AssignVehicleTrackerRequest req,
            UUID actorAccountId, boolean actorIsManagerOrAdmin) {
        requireNotLocked(getPlanOrThrow(planId), actorIsManagerOrAdmin);
        OperationVehicle vehicle = getVehicleOrThrow(planId, vehicleRowId);
        String code = StringUtils.hasText(req.getDeviceCode())
                ? req.getDeviceCode().trim().toUpperCase(Locale.ROOT) : null;
        if (code != null) {
            Tracker tracker = trackerRepository.findByDeviceCode(code)
                    .orElseThrow(() -> new AppException("TRK_DEVICE_NOT_FOUND",
                            "Tracker not found", HttpStatus.NOT_FOUND));
            if (tracker.getStatus() != TrackerStatus.AVAILABLE) {
                throw new AppException("TRK_DEVICE_NOT_AVAILABLE",
                        "Cannot assign a tracker that is not AVAILABLE", HttpStatus.UNPROCESSABLE_ENTITY);
            }
        }
        vehicle.setTrackerDeviceCode(code);
        return toResponse(vehicleRepository.save(vehicle));
    }

    @Override
    @Transactional
    public void assignStudent(UUID planId, UUID rosterStudentId, AssignStudentVehicleRequest req,
            UUID actorAccountId, boolean actorIsManagerOrAdmin) {
        requireNotLocked(getPlanOrThrow(planId), actorIsManagerOrAdmin);
        BookingRosterStudent student = rosterStudentRepository.findById(rosterStudentId)
                .orElseThrow(() -> new AppException("ROSTER_STUDENT_NOT_FOUND",
                        "Roster student not found", HttpStatus.NOT_FOUND));
        if (!student.getOperationPlanId().equals(planId)) {
            throw new AppException("ROSTER_STUDENT_NOT_FOUND",
                    "Roster student does not belong to this plan", HttpStatus.NOT_FOUND);
        }

        OperationVehicleRoster existing = vehicleRosterRepository
                .findFirstByOperationPlanIdAndRosterStudentIdAndActiveTrue(planId, rosterStudentId)
                .orElse(null);
        boolean alreadyOnTargetVehicle = existing != null
                && existing.getOperationVehicleId().equals(req.getOperationVehicleId());
        if (alreadyOnTargetVehicle) {
            return;
        }

        Instant now = Instant.now();
        if (req.getOperationVehicleId() == null) {
            if (existing != null) {
                existing.unassign(now);
                vehicleRosterRepository.save(existing);
            }
            return;
        }
        OperationVehicle vehicle = getVehicleOrThrow(planId, req.getOperationVehicleId());
        if (existing == null) {
            vehicleRosterRepository.save(new OperationVehicleRoster(
                    planId, vehicle.getId(), rosterStudentId, actorAccountId));
        } else {
            existing.reassign(vehicle.getId(), actorAccountId, now);
            vehicleRosterRepository.save(existing);
        }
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
        int studentCount = (int) vehicleRosterRepository.countByOperationVehicleIdAndActiveTrue(v.getId());
        String guideName = null;
        if (v.getTourGuideProfileId() != null) {
            guideName = tourGuideProfileRepository.findById(v.getTourGuideProfileId())
                    .map(p -> p.getAccount().getFullName())
                    .orElse(null);
        }
        return new OperationVehicleResponse(v.getId(), v.getVehicleType(), v.getVehicleId(), v.getSeatCapacity(),
                v.getPlateNumber(), v.getDriverName(), v.getDriverPhone(), v.getTourGuideProfileId(), guideName,
                v.getTrackerDeviceCode(), studentCount, v.getCreatedAt(), v.getUpdatedAt());
    }
}
