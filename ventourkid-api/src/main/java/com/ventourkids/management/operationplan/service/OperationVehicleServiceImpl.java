package com.ventourkids.management.operationplan.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.entity.TourGuideProfile;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.features.roster.entity.BookingRosterAccompanying;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.repository.BookingRosterAccompanyingRepository;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.features.tracking.dto.DeviceDto.AssignTrackerRequest;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import com.ventourkids.features.tracking.service.TrackerAssignmentService;
import com.ventourkids.management.gpsdevice.entity.Tracker;
import com.ventourkids.management.gpsdevice.entity.TrackerStatus;
import com.ventourkids.management.gpsdevice.repository.TrackerRepository;
import com.ventourkids.management.operationplan.dto.AssignAccompanyingVehicleRequest;
import com.ventourkids.management.operationplan.dto.AssignStudentVehicleRequest;
import com.ventourkids.management.operationplan.dto.AssignVehicleGuideRequest;
import com.ventourkids.management.operationplan.dto.AssignVehicleTrackerRequest;
import com.ventourkids.management.operationplan.dto.AutoAssignVehicleResponse;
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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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
    private final BookingRosterAccompanyingRepository accompanyingRepository;
    private final TourGuideProfileRepository tourGuideProfileRepository;
    private final TrackerRepository trackerRepository;
    private final TrackerAssignmentRepository trackerAssignmentRepository;
    private final TrackerAssignmentService trackerAssignmentService;
    private final OperationResourceAvailabilityService resourceAvailabilityService;

    public OperationVehicleServiceImpl(OperationVehicleRepository vehicleRepository,
            OperationVehicleRosterRepository vehicleRosterRepository,
            OperationPlanRepository planRepository,
            VehicleRepository registryVehicleRepository,
            BookingRosterStudentRepository rosterStudentRepository,
            BookingRosterAccompanyingRepository accompanyingRepository,
            TourGuideProfileRepository tourGuideProfileRepository,
            TrackerRepository trackerRepository,
            TrackerAssignmentRepository trackerAssignmentRepository,
            TrackerAssignmentService trackerAssignmentService,
            OperationResourceAvailabilityService resourceAvailabilityService) {
        this.vehicleRepository = vehicleRepository;
        this.vehicleRosterRepository = vehicleRosterRepository;
        this.planRepository = planRepository;
        this.registryVehicleRepository = registryVehicleRepository;
        this.rosterStudentRepository = rosterStudentRepository;
        this.accompanyingRepository = accompanyingRepository;
        this.tourGuideProfileRepository = tourGuideProfileRepository;
        this.trackerRepository = trackerRepository;
        this.trackerAssignmentRepository = trackerAssignmentRepository;
        this.trackerAssignmentService = trackerAssignmentService;
        this.resourceAvailabilityService = resourceAvailabilityService;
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
        if (vehicleRepository.existsByOperationPlanIdAndVehicleIdAndIdNot(
                planId, registryVehicle.getId(), vehicle.getId())) {
            throw new AppException("OPPLAN_VEHICLE_ALREADY_LINKED",
                    "This vehicle is already linked to another vehicle slot in this operation plan",
                    HttpStatus.CONFLICT);
        }
        resourceAvailabilityService.validateVehicle(planId, registryVehicle.getId());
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
        String previousCode = vehicle.getTrackerDeviceCode();

        if (code == null) {
            releaseVehicleTrackerAssignments(vehicle.getId());
            vehicle.setTrackerDeviceCode(null);
            return toResponse(vehicleRepository.save(vehicle));
        }

        if (code.equals(previousCode)) {
            return toResponse(vehicle);
        }

        Tracker tracker = trackerRepository.findByDeviceCode(code)
                .orElseThrow(() -> new AppException("TRK_DEVICE_NOT_FOUND",
                        "Tracker not found", HttpStatus.NOT_FOUND));
        if (tracker.getStatus() != TrackerStatus.AVAILABLE && tracker.getStatus() != TrackerStatus.IN_USE) {
            throw new AppException("TRK_DEVICE_NOT_AVAILABLE",
                    "Cannot reserve a tracker that is unavailable for operation", HttpStatus.UNPROCESSABLE_ENTITY);
        }
        if (vehicleRepository.existsOtherByOperationPlanIdAndTrackerDeviceCodeIgnoreCase(
                planId, code, vehicle.getId())) {
            throw new AppException("OPPLAN_TRACKER_ALREADY_ASSIGNED",
                    "This tracker is already assigned to another vehicle slot in this operation plan",
                    HttpStatus.CONFLICT);
        }
        resourceAvailabilityService.validateTracker(planId, code);
        // This is a reservation only. The live tracker assignment is created when the plan reaches READY.
        releaseVehicleTrackerAssignments(vehicle.getId());

        vehicle.setTrackerDeviceCode(code);
        return toResponse(vehicleRepository.save(vehicle));
    }

    /** Activates reservations only after the plan has passed every READY gate. */
    @Transactional
    public void activateReservedTrackers(UUID planId, UUID actorAccountId) {
        for (OperationVehicle vehicle : vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(planId)) {
            String code = vehicle.getTrackerDeviceCode();
            if (!StringUtils.hasText(code)
                    || !trackerAssignmentRepository.findByOperationVehicleIdAndActiveTrue(vehicle.getId()).isEmpty()) {
                continue;
            }
            AssignTrackerRequest request = AssignTrackerRequest.builder()
                    .deviceCode(code)
                    .operationPlanId(planId)
                    .targetType("VEHICLE")
                    .operationVehicleId(vehicle.getId())
                    .targetId(vehicle.getId())
                    .build();
            trackerAssignmentService.assignTracker(request, actorAccountId);
        }
    }

    /** Stops telemetry while preserving the reservation stored on operation_vehicles. */
    @Transactional
    public void deactivatePlanTrackers(UUID planId) {
        for (OperationVehicle vehicle : vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(planId)) {
            releaseVehicleTrackerAssignments(vehicle.getId());
        }
    }

    private void releaseVehicleTrackerAssignments(UUID operationVehicleId) {
        for (TrackerAssignment assignment : trackerAssignmentRepository
                .findByOperationVehicleIdAndActiveTrue(operationVehicleId)) {
            trackerAssignmentService.unassignTracker(assignment.getId());
        }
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

    @Override
    @Transactional
    public void assignAccompanying(UUID planId, UUID accompanyingId, AssignAccompanyingVehicleRequest req,
            UUID actorAccountId, boolean actorIsManagerOrAdmin) {
        requireNotLocked(getPlanOrThrow(planId), actorIsManagerOrAdmin);
        BookingRosterAccompanying accompanying = accompanyingRepository.findById(accompanyingId)
                .orElseThrow(() -> new AppException("ACCOMPANYING_NOT_FOUND",
                        "Accompanying adult not found", HttpStatus.NOT_FOUND));
        if (!accompanying.getOperationPlanId().equals(planId)) {
            throw new AppException("ACCOMPANYING_NOT_FOUND",
                    "Accompanying adult does not belong to this plan", HttpStatus.NOT_FOUND);
        }
        if (req.getOperationVehicleId() == null) {
            accompanying.setOperationVehicleId(null);
        } else {
            OperationVehicle vehicle = getVehicleOrThrow(planId, req.getOperationVehicleId());
            accompanying.setOperationVehicleId(vehicle.getId());
        }
        accompanyingRepository.save(accompanying);
    }

    @Override
    @Transactional
    public AutoAssignVehicleResponse autoAssignByClass(UUID planId, UUID actorAccountId,
            boolean actorIsManagerOrAdmin) {
        requireNotLocked(getPlanOrThrow(planId), actorIsManagerOrAdmin);

        List<BookingRosterStudent> activeStudents = rosterStudentRepository
                .findByOperationPlan_IdAndRosterStatus(planId, RosterStatus.ACTIVE);
        List<UUID> activeStudentIds = activeStudents.stream().map(BookingRosterStudent::getId).toList();
        Set<UUID> alreadyAssigned = new HashSet<>(
                vehicleRosterRepository.findAssignedStudentIds(planId, activeStudentIds));

        // Gom theo lớp: sort ổn định theo className rồi createdAt giữ nguyên thứ tự import trong
        // cùng lớp — bin-pack tuần tự theo thứ tự này tự nhiên giữ học sinh cùng lớp gần nhau,
        // không cần group tường minh (businessflow §8 nghiên cứu auto-assign 2026-07-24).
        List<BookingRosterStudent> pending = activeStudents.stream()
                .filter(s -> !alreadyAssigned.contains(s.getId()))
                .sorted(Comparator.comparing(BookingRosterStudent::getClassName, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(BookingRosterStudent::getCreatedAt))
                .toList();

        // Xe chưa khai seatCapacity bị bỏ qua (không đoán số) — operator tự điền rồi chạy lại sau.
        Map<UUID, Integer> remainingSeats = new LinkedHashMap<>();
        for (OperationVehicle vehicle : vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(planId)) {
            if (vehicle.getSeatCapacity() == null || vehicle.getSeatCapacity() <= 0) {
                continue;
            }
            int occupied = (int) vehicleRosterRepository.countByOperationVehicleIdAndActiveTrue(vehicle.getId());
            int free = vehicle.getSeatCapacity() - occupied;
            if (free > 0) {
                remainingSeats.put(vehicle.getId(), free);
            }
        }

        List<OperationVehicleRoster> newAssignments = new ArrayList<>();
        for (BookingRosterStudent student : pending) {
            UUID targetVehicleId = remainingSeats.entrySet().stream()
                    .filter(entry -> entry.getValue() > 0)
                    .map(Map.Entry::getKey)
                    .findFirst()
                    .orElse(null);
            if (targetVehicleId == null) {
                break;
            }
            newAssignments.add(new OperationVehicleRoster(planId, targetVehicleId, student.getId(), actorAccountId));
            remainingSeats.merge(targetVehicleId, -1, Integer::sum);
        }
        vehicleRosterRepository.saveAll(newAssignments);

        return new AutoAssignVehicleResponse(newAssignments.size(), pending.size() - newAssignments.size());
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
                v.getTrackerDeviceCode(), v.getExternalLabel(), studentCount, v.getCreatedAt(), v.getUpdatedAt());
    }
}
