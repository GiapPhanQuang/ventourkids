package com.ventourkids.management.operationplan.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.entity.TourGuideProfile;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.management.gpsdevice.entity.Tracker;
import com.ventourkids.management.gpsdevice.entity.TrackerStatus;
import com.ventourkids.management.gpsdevice.repository.TrackerRepository;
import com.ventourkids.management.operationplan.dto.AssignGroupGuideRequest;
import com.ventourkids.management.operationplan.dto.AssignGroupTrackerRequest;
import com.ventourkids.management.operationplan.dto.AssignGroupVehicleRequest;
import com.ventourkids.management.operationplan.dto.AssignStudentGroupRequest;
import com.ventourkids.management.operationplan.dto.CreateOperationGroupRequest;
import com.ventourkids.management.operationplan.dto.OperationGroupResponse;
import com.ventourkids.management.operationplan.dto.UpdateOperationGroupRequest;
import com.ventourkids.management.operationplan.entity.OperationGroup;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.entity.OperationVehicleRoster;
import com.ventourkids.management.operationplan.repository.OperationGroupRepository;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRosterRepository;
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
public class OperationGroupServiceImpl implements OperationGroupService {

    /** BR-36 — sửa nhóm/xe/HDV sau khi plan đã khoá cần TM/Admin authorize. */
    private static final Set<OperationPlanStatus> LOCKED_STATUSES = EnumSet.of(
            OperationPlanStatus.READY, OperationPlanStatus.IN_PROGRESS,
            OperationPlanStatus.COMPLETED, OperationPlanStatus.CANCELLED);

    private final OperationGroupRepository groupRepository;
    private final OperationPlanRepository planRepository;
    private final OperationVehicleRepository vehicleRepository;
    private final OperationVehicleRosterRepository vehicleRosterRepository;
    private final BookingRosterStudentRepository rosterStudentRepository;
    private final TourGuideProfileRepository tourGuideProfileRepository;
    private final TrackerRepository trackerRepository;

    public OperationGroupServiceImpl(OperationGroupRepository groupRepository,
            OperationPlanRepository planRepository,
            OperationVehicleRepository vehicleRepository,
            OperationVehicleRosterRepository vehicleRosterRepository,
            BookingRosterStudentRepository rosterStudentRepository,
            TourGuideProfileRepository tourGuideProfileRepository,
            TrackerRepository trackerRepository) {
        this.groupRepository = groupRepository;
        this.planRepository = planRepository;
        this.vehicleRepository = vehicleRepository;
        this.vehicleRosterRepository = vehicleRosterRepository;
        this.rosterStudentRepository = rosterStudentRepository;
        this.tourGuideProfileRepository = tourGuideProfileRepository;
        this.trackerRepository = trackerRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OperationGroupResponse> findByPlan(UUID planId) {
        return groupRepository.findByOperationPlanIdOrderByCreatedAtAsc(planId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public OperationGroupResponse create(UUID planId, CreateOperationGroupRequest req, UUID actorAccountId,
            boolean actorIsManagerOrAdmin) {
        requireNotLocked(getPlanOrThrow(planId), actorIsManagerOrAdmin);
        OperationGroup group = new OperationGroup();
        group.setOperationPlanId(planId);
        applyCreate(group, req);
        return toResponse(groupRepository.save(group));
    }

    @Override
    @Transactional
    public OperationGroupResponse update(UUID planId, UUID groupId, UpdateOperationGroupRequest req,
            UUID actorAccountId, boolean actorIsManagerOrAdmin) {
        requireNotLocked(getPlanOrThrow(planId), actorIsManagerOrAdmin);
        OperationGroup group = getGroupOrThrow(planId, groupId);
        applyCreate(group, req);
        return toResponse(groupRepository.save(group));
    }

    private void applyCreate(OperationGroup group, CreateOperationGroupRequest req) {
        group.setName(req.getName().trim());
        group.setTeacherName(StringUtils.hasText(req.getTeacherName()) ? req.getTeacherName().trim() : null);
        group.setTeacherPhone(StringUtils.hasText(req.getTeacherPhone()) ? req.getTeacherPhone().trim() : null);
    }

    @Override
    @Transactional
    public void delete(UUID planId, UUID groupId, UUID actorAccountId, boolean actorIsManagerOrAdmin) {
        requireNotLocked(getPlanOrThrow(planId), actorIsManagerOrAdmin);
        groupRepository.delete(getGroupOrThrow(planId, groupId));
    }

    @Override
    @Transactional
    public OperationGroupResponse assignVehicle(UUID planId, UUID groupId, AssignGroupVehicleRequest req,
            UUID actorAccountId, boolean actorIsManagerOrAdmin) {
        requireNotLocked(getPlanOrThrow(planId), actorIsManagerOrAdmin);
        OperationGroup group = getGroupOrThrow(planId, groupId);
        if (req.getOperationVehicleId() != null) {
            OperationVehicle vehicle = vehicleRepository.findById(req.getOperationVehicleId())
                    .orElseThrow(() -> new AppException("OPPLAN_VEHICLE_NOT_FOUND",
                            "Operation vehicle not found", HttpStatus.NOT_FOUND));
            if (!vehicle.getOperationPlanId().equals(planId)) {
                throw new AppException("OPPLAN_VEHICLE_NOT_FOUND",
                        "Operation vehicle does not belong to this plan", HttpStatus.NOT_FOUND);
            }
        }
        group.setOperationVehicleId(req.getOperationVehicleId());
        return toResponse(groupRepository.save(group));
    }

    @Override
    @Transactional
    public OperationGroupResponse assignGuide(UUID planId, UUID groupId, AssignGroupGuideRequest req,
            UUID actorAccountId, boolean actorIsManagerOrAdmin) {
        requireNotLocked(getPlanOrThrow(planId), actorIsManagerOrAdmin);
        OperationGroup group = getGroupOrThrow(planId, groupId);
        if (req.getTourGuideProfileId() != null) {
            TourGuideProfile guide = tourGuideProfileRepository.findById(req.getTourGuideProfileId())
                    .orElseThrow(() -> new AppException("TGD_GUIDE_NOT_FOUND",
                            "Tour guide not found", HttpStatus.NOT_FOUND));
            if (guide.getStatus() != TourGuideStatus.ACTIVE) {
                throw new AppException("TGD_GUIDE_NOT_ACTIVE",
                        "Cannot assign an inactive tour guide", HttpStatus.UNPROCESSABLE_ENTITY);
            }
        }
        group.setTourGuideProfileId(req.getTourGuideProfileId());
        return toResponse(groupRepository.save(group));
    }

    @Override
    @Transactional
    public OperationGroupResponse assignTracker(UUID planId, UUID groupId, AssignGroupTrackerRequest req,
            UUID actorAccountId, boolean actorIsManagerOrAdmin) {
        requireNotLocked(getPlanOrThrow(planId), actorIsManagerOrAdmin);
        OperationGroup group = getGroupOrThrow(planId, groupId);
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
        group.setTrackerDeviceCode(code);
        return toResponse(groupRepository.save(group));
    }

    @Override
    @Transactional
    public void assignStudent(UUID planId, UUID rosterStudentId, AssignStudentGroupRequest req,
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

        if (req.getOperationGroupId() == null) {
            if (existing != null) {
                existing.unassign(Instant.now());
                vehicleRosterRepository.save(existing);
            }
            return;
        }

        OperationGroup group = getGroupOrThrow(planId, req.getOperationGroupId());
        if (group.getOperationVehicleId() == null) {
            throw new AppException("OPPLAN_GROUP_VEHICLE_REQUIRED",
                    "Assign a vehicle to the group before placing students into it",
                    HttpStatus.UNPROCESSABLE_ENTITY);
        }

        Instant now = Instant.now();
        if (existing == null) {
            vehicleRosterRepository.save(new OperationVehicleRoster(
                    planId, group.getOperationVehicleId(), rosterStudentId, actorAccountId));
        } else {
            existing.reassign(group.getOperationVehicleId(), actorAccountId, now);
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

    private OperationGroup getGroupOrThrow(UUID planId, UUID groupId) {
        OperationGroup group = groupRepository.findById(groupId)
                .orElseThrow(() -> new AppException("OPPLAN_GROUP_NOT_FOUND",
                        "Operation group not found", HttpStatus.NOT_FOUND));
        if (!group.getOperationPlanId().equals(planId)) {
            throw new AppException("OPPLAN_GROUP_NOT_FOUND",
                    "Operation group does not belong to this plan", HttpStatus.NOT_FOUND);
        }
        return group;
    }

    private OperationPlan getPlanOrThrow(UUID planId) {
        return planRepository.findById(planId)
                .orElseThrow(() -> new AppException("OPPLAN_NOT_FOUND",
                        "Operation plan not found", HttpStatus.NOT_FOUND));
    }

    private OperationGroupResponse toResponse(OperationGroup g) {
        int studentCount = g.getOperationVehicleId() == null
                ? 0
                : (int) vehicleRosterRepository.countByOperationVehicleIdAndActiveTrue(g.getOperationVehicleId());
        String guideName = null;
        if (g.getTourGuideProfileId() != null) {
            guideName = tourGuideProfileRepository.findById(g.getTourGuideProfileId())
                    .map(p -> p.getAccount().getFullName())
                    .orElse(null);
        }
        return new OperationGroupResponse(g.getId(), g.getName(), g.getOperationVehicleId(),
                g.getTourGuideProfileId(), guideName, g.getTeacherName(), g.getTeacherPhone(),
                g.getTrackerDeviceCode(), studentCount);
    }
}
