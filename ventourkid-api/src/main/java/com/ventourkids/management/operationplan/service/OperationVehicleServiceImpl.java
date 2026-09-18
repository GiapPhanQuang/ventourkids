package com.ventourkids.management.operationplan.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.common.validation.PhoneNumberValidator;
import com.ventourkids.features.attendance.event.VehicleReplacedAfterInspectionFailEvent;
import com.ventourkids.features.attendance.service.VehicleInspectionService;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.identity.entity.TourGuideProfile;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.features.notification.service.GuideTourAssignmentNotifier;
import com.ventourkids.features.roster.dto.AddPlanGuideRequest;
import com.ventourkids.features.roster.entity.AccompanyingParticipantRole;
import com.ventourkids.features.roster.entity.AccompanyingRosterStatus;
import com.ventourkids.features.roster.entity.BookingRosterAccompanying;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.repository.BookingRosterAccompanyingRepository;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.features.roster.service.BookingRosterAccompanyingService;

import com.ventourkids.management.operationplan.dto.AssignAccompanyingVehicleRequest;
import com.ventourkids.management.operationplan.dto.AssignStudentVehicleRequest;
import com.ventourkids.management.operationplan.dto.AssignVehicleGuideRequest;
import com.ventourkids.management.operationplan.dto.CreateOperationVehicleRequest;
import com.ventourkids.management.operationplan.dto.OperationVehicleResponse;
import com.ventourkids.management.operationplan.dto.PlaceVehicleGuideRequest;
import com.ventourkids.management.operationplan.dto.UpdateOperationVehicleRequest;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.entity.OperationVehicleRoster;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRosterRepository;
import com.ventourkids.management.tourguide.entity.TourGuideStatus;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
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
    private final BookingRosterStudentRepository rosterStudentRepository;
    private final BookingRosterAccompanyingRepository accompanyingRepository;
    private final TourGuideProfileRepository tourGuideProfileRepository;
    private final OperationResourceAvailabilityService resourceAvailabilityService;
    private final BookingRosterAccompanyingService accompanyingService;
    private final BookingRepository bookingRepository;
    private final PhoneNumberValidator phoneNumberValidator;
    private final GuideTourAssignmentNotifier guideTourAssignmentNotifier;
    private final VehicleInspectionService vehicleInspectionService;
    private final ApplicationEventPublisher eventPublisher;

    public OperationVehicleServiceImpl(OperationVehicleRepository vehicleRepository,
            OperationVehicleRosterRepository vehicleRosterRepository,
            OperationPlanRepository planRepository,
            BookingRosterStudentRepository rosterStudentRepository,
            BookingRosterAccompanyingRepository accompanyingRepository,
            TourGuideProfileRepository tourGuideProfileRepository,
            OperationResourceAvailabilityService resourceAvailabilityService,
            BookingRosterAccompanyingService accompanyingService,
            BookingRepository bookingRepository,
            PhoneNumberValidator phoneNumberValidator,
            GuideTourAssignmentNotifier guideTourAssignmentNotifier,
            VehicleInspectionService vehicleInspectionService,
            ApplicationEventPublisher eventPublisher) {
        this.vehicleRepository = vehicleRepository;
        this.vehicleRosterRepository = vehicleRosterRepository;
        this.planRepository = planRepository;
        this.rosterStudentRepository = rosterStudentRepository;
        this.accompanyingRepository = accompanyingRepository;
        this.tourGuideProfileRepository = tourGuideProfileRepository;
        this.resourceAvailabilityService = resourceAvailabilityService;
        this.accompanyingService = accompanyingService;
        this.bookingRepository = bookingRepository;
        this.phoneNumberValidator = phoneNumberValidator;
        this.guideTourAssignmentNotifier = guideTourAssignmentNotifier;
        this.vehicleInspectionService = vehicleInspectionService;
        this.eventPublisher = eventPublisher;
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
            UUID actorAccountId, boolean actorIsManagerOrAdmin, UUID actorOperatorProfileId) {
        OperationPlan plan = getPlanOrThrow(planId);
        requireNotLocked(plan, actorIsManagerOrAdmin, actorOperatorProfileId);
        OperationVehicle vehicle = getVehicleOrThrow(planId, vehicleRowId);
        String previousPlate = vehicle.getPlateNumber();
        String previousDriver = vehicle.getDriverName();
        String previousPhone = vehicle.getDriverPhone();
        if (req.getSeatCapacity() != null) {
            vehicle.setSeatCapacity(req.getSeatCapacity());
        }
        if (req.getPlateNumber() != null) {
            String plate = req.getPlateNumber().trim();
            vehicle.setPlateNumber(plate.isEmpty() ? null : plate);
            resourceAvailabilityService.validatePlate(planId, vehicle.getPlateNumber(), vehicle.getId());
        }
        if (req.getDriverName() != null) {
            vehicle.setDriverName(req.getDriverName().trim());
        }
        if (req.getDriverPhone() != null) {
            if (!StringUtils.hasText(req.getDriverPhone())) {
                throw new AppException(
                        "PHONE_REQUIRED",
                        "Số điện thoại tài xế là bắt buộc",
                        HttpStatus.BAD_REQUEST);
            }
            vehicle.setDriverPhone(phoneNumberValidator.requireVietnameseMobile(req.getDriverPhone()));
        }
        OperationVehicle saved = vehicleRepository.save(vehicle);

        boolean identityChanged = !Objects.equals(normalize(previousPlate), normalize(saved.getPlateNumber()))
                || !Objects.equals(normalize(previousDriver), normalize(saved.getDriverName()))
                || !Objects.equals(normalize(previousPhone), normalize(saved.getDriverPhone()));
        if (identityChanged && vehicleInspectionService.hasFailureForVehicle(planId, saved.getId())) {
            vehicleInspectionService.recordVehicleReplacementAfterFail(
                    planId,
                    saved.getId(),
                    actorAccountId,
                    saved.getPlateNumber(),
                    saved.getDriverName(),
                    saved.getDriverPhone());
            eventPublisher.publishEvent(new VehicleReplacedAfterInspectionFailEvent(
                    planId,
                    saved.getId(),
                    actorAccountId,
                    previousPlate,
                    previousDriver,
                    previousPhone,
                    saved.getPlateNumber(),
                    saved.getDriverName(),
                    saved.getDriverPhone()));
        }
        return toResponse(saved);
    }

    @Override
    @Transactional
    public void delete(UUID planId, UUID vehicleRowId, UUID actorAccountId, boolean actorIsManagerOrAdmin) {
        requireNotLocked(getPlanOrThrow(planId), actorIsManagerOrAdmin);
        vehicleRepository.delete(getVehicleOrThrow(planId, vehicleRowId));
    }

    @Override
    @Transactional
    public OperationVehicleResponse assignGuide(UUID planId, UUID vehicleRowId, AssignVehicleGuideRequest req,
            UUID actorAccountId, boolean actorIsManagerOrAdmin) {
        OperationPlan plan = getPlanOrThrow(planId);
        requireNotLocked(plan, actorIsManagerOrAdmin);
        OperationVehicle vehicle = getVehicleOrThrow(planId, vehicleRowId);
        if (req.getTourGuideProfileId() != null) {
            TourGuideProfile guide = tourGuideProfileRepository.findById(req.getTourGuideProfileId())
                    .orElseThrow(() -> new AppException("TGD_GUIDE_NOT_FOUND",
                            "Tour guide not found", HttpStatus.NOT_FOUND));
            if (guide.getStatus() != TourGuideStatus.ACTIVE) {
                throw new AppException("TGD_GUIDE_NOT_ACTIVE",
                        "Cannot assign an inactive tour guide", HttpStatus.UNPROCESSABLE_ENTITY);
            }
            rejectIfGuideAlreadyOnOtherVehicle(planId, vehicle.getId(), req.getTourGuideProfileId(), null);
            rejectIfVehicleGuideSlotOccupied(vehicle, req.getTourGuideProfileId(), null);
            resourceAvailabilityService.validateGuide(planId, req.getTourGuideProfileId());
        }
        vehicle.setTourGuideProfileId(req.getTourGuideProfileId());
        OperationVehicle saved = vehicleRepository.save(vehicle);
        if (req.getTourGuideProfileId() != null) {
            guideTourAssignmentNotifier.notifyIfPlanReady(plan, req.getTourGuideProfileId());
        }
        return toResponse(saved);
    }

    @Override
    @Transactional
    public OperationVehicleResponse placeGuide(UUID planId, UUID vehicleRowId, PlaceVehicleGuideRequest req,
            UUID actorAccountId, boolean actorIsManagerOrAdmin) {
        OperationPlan plan = getPlanOrThrow(planId);
        requireNotLocked(plan, actorIsManagerOrAdmin);
        OperationVehicle vehicle = getVehicleOrThrow(planId, vehicleRowId);
        if (req == null
                || (req.getAccompanyingId() == null && req.getRegistryGuideId() == null)
                || (req.getAccompanyingId() != null && req.getRegistryGuideId() != null)) {
            throw new AppException("OPPLAN_GUIDE_PLACEMENT_INVALID",
                    "Provide exactly one of accompanyingId or registryGuideId", HttpStatus.BAD_REQUEST);
        }

        BookingRosterAccompanying accompanying = resolveAccompanyingForPlacement(planId, req, actorAccountId);
        if (accompanying.getParticipantRole() != AccompanyingParticipantRole.TOUR_GUIDE) {
            throw new AppException("OPPLAN_GUIDE_PLACEMENT_INVALID",
                    "Accompanying row is not a tour guide", HttpStatus.UNPROCESSABLE_ENTITY);
        }

        UUID previousVehicleId = accompanying.getOperationVehicleId();
        if (!Objects.equals(previousVehicleId, vehicle.getId())) {
            enforceTourGuideVehiclePlacement(planId, vehicle, accompanying);
        }
        accompanying.setOperationVehicleId(vehicle.getId());
        accompanyingRepository.save(accompanying);
        if (!Objects.equals(previousVehicleId, vehicle.getId())) {
            syncPrimaryGuideAfterUnassign(planId, previousVehicleId, accompanying);
        }
        syncPrimaryGuideAfterAssign(vehicle, accompanying);
        if (accompanying.getUserProfileId() != null) {
            guideTourAssignmentNotifier.notifyIfPlanReady(plan, accompanying.getUserProfileId());
        } else if (accompanying.getAccountId() != null) {
            guideTourAssignmentNotifier.notifyAccountIfPlanReady(plan, accompanying.getAccountId());
        }
        return toResponse(getVehicleOrThrow(planId, vehicleRowId));
    }

    @Override
    @Transactional
    public OperationVehicleResponse clearGuidePlacement(UUID planId, UUID vehicleRowId,
            UUID actorAccountId, boolean actorIsManagerOrAdmin) {
        requireNotLocked(getPlanOrThrow(planId), actorIsManagerOrAdmin);
        OperationVehicle vehicle = getVehicleOrThrow(planId, vehicleRowId);
        List<BookingRosterAccompanying> guidesOnVehicle = accompanyingRepository
                .findByOperationVehicleIdAndParticipantRoleAndRosterStatus(
                        vehicle.getId(),
                        AccompanyingParticipantRole.TOUR_GUIDE,
                        AccompanyingRosterStatus.ACTIVE);
        for (BookingRosterAccompanying guide : guidesOnVehicle) {
            UUID previousVehicleId = guide.getOperationVehicleId();
            guide.setOperationVehicleId(null);
            accompanyingRepository.save(guide);
            syncPrimaryGuideAfterUnassign(planId, previousVehicleId, guide);
        }
        if (vehicle.getTourGuideProfileId() != null && guidesOnVehicle.isEmpty()) {
            vehicle.setTourGuideProfileId(null);
            vehicleRepository.save(vehicle);
        }
        return toResponse(getVehicleOrThrow(planId, vehicleRowId));
    }

    private BookingRosterAccompanying resolveAccompanyingForPlacement(
            UUID planId, PlaceVehicleGuideRequest req, UUID actorAccountId) {
        if (req.getAccompanyingId() != null) {
            BookingRosterAccompanying accompanying = accompanyingRepository.findById(req.getAccompanyingId())
                    .orElseThrow(() -> new AppException("ACCOMPANYING_NOT_FOUND",
                            "Accompanying adult not found", HttpStatus.NOT_FOUND));
            if (!accompanying.getOperationPlanId().equals(planId)) {
                throw new AppException("ACCOMPANYING_NOT_FOUND",
                        "Accompanying adult does not belong to this plan", HttpStatus.NOT_FOUND);
            }
            return accompanying;
        }

        UUID registryGuideId = req.getRegistryGuideId();
        BookingRosterAccompanying existing = accompanyingRepository
                .findByOperationPlan_IdAndParticipantRoleAndRosterStatus(
                        planId,
                        AccompanyingParticipantRole.TOUR_GUIDE,
                        AccompanyingRosterStatus.ACTIVE)
                .stream()
                .filter(row -> registryGuideId.equals(row.getUserProfileId()))
                .findFirst()
                .orElse(null);
        if (existing != null) {
            return existing;
        }

        OperationPlan plan = getPlanOrThrow(planId);
        Booking booking = bookingRepository.findById(plan.getBookingId())
                .orElseThrow(() -> new AppException("BOOKING_NOT_FOUND",
                        "Booking not found for operation plan", HttpStatus.NOT_FOUND));
        AddPlanGuideRequest addReq = new AddPlanGuideRequest();
        addReq.setRegistryGuideId(registryGuideId);
        return accompanyingService.addGuideToPlan(
                plan, booking.getSchoolId(), booking.getDesiredTourDate(), addReq, actorAccountId);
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
        UUID previousVehicleId = accompanying.getOperationVehicleId();
        if (req.getOperationVehicleId() == null) {
            accompanying.setOperationVehicleId(null);
            accompanyingRepository.save(accompanying);
            syncPrimaryGuideAfterUnassign(planId, previousVehicleId, accompanying);
            return;
        }

        OperationVehicle vehicle = getVehicleOrThrow(planId, req.getOperationVehicleId());
        if (accompanying.getParticipantRole() == AccompanyingParticipantRole.TOUR_GUIDE
                && !Objects.equals(previousVehicleId, vehicle.getId())) {
            enforceTourGuideVehiclePlacement(planId, vehicle, accompanying);
        }
        accompanying.setOperationVehicleId(vehicle.getId());
        accompanyingRepository.save(accompanying);
        if (!Objects.equals(previousVehicleId, vehicle.getId())) {
            syncPrimaryGuideAfterUnassign(planId, previousVehicleId, accompanying);
        }
        syncPrimaryGuideAfterAssign(vehicle, accompanying);
    }

    /**
     * Soft-reserve HDV (cross-plan APPROVED+) and hard-enforce 1 HDV / 1 xe within the plan.
     */
    private void enforceTourGuideVehiclePlacement(
            UUID planId, OperationVehicle vehicle, BookingRosterAccompanying accompanying) {
        UUID guideProfileId = accompanying.getUserProfileId();
        rejectIfVehicleGuideSlotOccupied(vehicle, guideProfileId, accompanying.getId());
        if (guideProfileId != null) {
            rejectIfGuideAlreadyOnOtherVehicle(planId, vehicle.getId(), guideProfileId, accompanying.getId());
            TourGuideProfile guide = tourGuideProfileRepository.findById(guideProfileId).orElse(null);
            if (guide != null && guide.getStatus() == TourGuideStatus.ACTIVE) {
                resourceAvailabilityService.validateGuide(planId, guideProfileId);
            }
        }
    }

    private void rejectIfVehicleGuideSlotOccupied(
            OperationVehicle vehicle, UUID incomingGuideProfileId, UUID accompanyingIdToIgnore) {
        List<BookingRosterAccompanying> guidesOnVehicle = accompanyingRepository
                .findByOperationVehicleIdAndParticipantRoleAndRosterStatus(
                        vehicle.getId(),
                        AccompanyingParticipantRole.TOUR_GUIDE,
                        AccompanyingRosterStatus.ACTIVE)
                .stream()
                .filter(g -> accompanyingIdToIgnore == null || !g.getId().equals(accompanyingIdToIgnore))
                .toList();
        if (!guidesOnVehicle.isEmpty()) {
            throw new AppException("OPPLAN_GUIDE_SLOT_OCCUPIED",
                    "This vehicle already has a tour guide assigned. Unassign them first (1 guide per vehicle).",
                    HttpStatus.CONFLICT);
        }
        if (vehicle.getTourGuideProfileId() != null
                && (incomingGuideProfileId == null
                        || !vehicle.getTourGuideProfileId().equals(incomingGuideProfileId))) {
            throw new AppException("OPPLAN_GUIDE_SLOT_OCCUPIED",
                    "This vehicle already has a primary tour guide assigned. Unassign them first (1 guide per vehicle).",
                    HttpStatus.CONFLICT);
        }
    }

    private void rejectIfGuideAlreadyOnOtherVehicle(
            UUID planId, UUID targetVehicleId, UUID guideProfileId, UUID accompanyingIdToIgnore) {
        if (guideProfileId == null) {
            return;
        }
        if (vehicleRepository.existsByOperationPlanIdAndTourGuideProfileIdAndIdNot(
                planId, guideProfileId, targetVehicleId)) {
            throw new AppException("OPPLAN_GUIDE_ALREADY_ON_VEHICLE",
                    "This tour guide is already assigned to another vehicle in this operation plan",
                    HttpStatus.CONFLICT);
        }
        boolean onOtherAccompanying = accompanyingRepository
                .findByOperationPlan_IdAndParticipantRoleAndRosterStatus(
                        planId,
                        AccompanyingParticipantRole.TOUR_GUIDE,
                        AccompanyingRosterStatus.ACTIVE)
                .stream()
                .filter(g -> accompanyingIdToIgnore == null || !g.getId().equals(accompanyingIdToIgnore))
                .filter(g -> Objects.equals(g.getUserProfileId(), guideProfileId))
                .anyMatch(g -> g.getOperationVehicleId() != null
                        && !g.getOperationVehicleId().equals(targetVehicleId));
        if (onOtherAccompanying) {
            throw new AppException("OPPLAN_GUIDE_ALREADY_ON_VEHICLE",
                    "This tour guide is already assigned to another vehicle in this operation plan",
                    HttpStatus.CONFLICT);
        }
    }

    /** Set tour_guide_profile_id when a TOUR_GUIDE is placed on a vehicle (livestream / READY gate). */
    private void syncPrimaryGuideAfterAssign(OperationVehicle vehicle, BookingRosterAccompanying accompanying) {
        if (accompanying.getParticipantRole() != AccompanyingParticipantRole.TOUR_GUIDE) {
            return;
        }
        if (accompanying.getUserProfileId() == null) {
            return;
        }
        TourGuideProfile guide = tourGuideProfileRepository.findById(accompanying.getUserProfileId()).orElse(null);
        if (guide == null || guide.getStatus() != TourGuideStatus.ACTIVE) {
            return;
        }
        vehicle.setTourGuideProfileId(guide.getId());
        vehicleRepository.save(vehicle);
    }

    /** Clear primary guide slot when the TOUR_GUIDE leaves the vehicle (1 guide / vehicle). */
    private void syncPrimaryGuideAfterUnassign(
            UUID planId, UUID previousVehicleId, BookingRosterAccompanying accompanying) {
        if (previousVehicleId == null) {
            return;
        }
        if (accompanying.getParticipantRole() != AccompanyingParticipantRole.TOUR_GUIDE) {
            return;
        }
        OperationVehicle vehicle = getVehicleOrThrow(planId, previousVehicleId);
        if (!Objects.equals(vehicle.getTourGuideProfileId(), accompanying.getUserProfileId())) {
            return;
        }
        vehicle.setTourGuideProfileId(null);
        vehicleRepository.save(vehicle);
    }

    private void requireNotLocked(OperationPlan plan, boolean actorIsManagerOrAdmin) {
        requireNotLocked(plan, actorIsManagerOrAdmin, null);
    }

    private void requireNotLocked(
            OperationPlan plan, boolean actorIsManagerOrAdmin, UUID actorOperatorProfileId) {
        if (!LOCKED_STATUSES.contains(plan.getStatus())) {
            return;
        }
        if (actorIsManagerOrAdmin) {
            return;
        }
        boolean fieldReplaceWindow = plan.getStatus() == OperationPlanStatus.READY
                || plan.getStatus() == OperationPlanStatus.IN_PROGRESS;
        boolean isLead = actorOperatorProfileId != null
                && actorOperatorProfileId.equals(plan.getLeadOperatorStaffProfileId());
        if (fieldReplaceWindow && isLead) {
            return;
        }
        throw new AppException("OPPLAN_LOCKED_CHANGE_FORBIDDEN",
                "Operation plan is locked — only a Tour Manager/Admin or the lead operator may change it now (BR-36)",
                HttpStatus.CONFLICT);
    }

    private static String normalize(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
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
                    .map(p -> p.getAccount() != null ? p.getAccount().getFullName() : null)
                    .orElse(null);
        }
        return new OperationVehicleResponse(v.getId(), v.getVehicleType(), v.getSeatCapacity(),
                v.getPlateNumber(), v.getDriverName(), v.getDriverPhone(), v.getTourGuideProfileId(), guideName,
                v.getExternalLabel(), studentCount, v.getCreatedAt(), v.getUpdatedAt());
    }
}
