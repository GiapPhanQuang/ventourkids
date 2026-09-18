package com.ventourkids.features.incident.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.service.SchoolTourAccessService;
import com.ventourkids.features.identity.entity.ParentProfile;
import com.ventourkids.features.identity.repository.ParentProfileRepository;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.features.incident.entity.IncidentReport;
import com.ventourkids.features.incident.entity.IncidentStatus;
import com.ventourkids.features.incident.service.IncidentTourContextResolver.TourContext;
import com.ventourkids.features.parent.repository.ParentTripLinkRepository;
import com.ventourkids.features.parent.repository.TripFieldGrantRepository;
import com.ventourkids.features.roster.entity.AccompanyingParticipantRole;
import com.ventourkids.features.roster.entity.AccompanyingRosterStatus;
import com.ventourkids.features.roster.repository.BookingRosterAccompanyingRepository;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import com.ventourkids.management.tourguide.entity.TourGuideStatus;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.Set;
import java.util.UUID;

/**
 * Object-level ACL for field incidents.
 *
 * <ul>
 *   <li>Tour Manager / Tour Operator / Admin / {@code INCIDENT_MANAGE}: view any tour anytime.</li>
 *   <li>Guide / Teacher / accompanying adults: only tours they are assigned to.</li>
 *   <li>School representatives: view-only for tours belonging to their school.</li>
 *   <li>Parents: tours where they have an active trip link (and for by-student, that child).</li>
 *   <li>Original reporter: can always view their own report.</li>
 * </ul>
 *
 * <p>Raw-SQL-to-repository migration (2026-08-14, Phase 1): every query here used to run through
 * {@code JdbcTemplate} directly against {@code parent_links}/{@code trip_field_grants}/
 * {@code operation_vehicles} — all of which already have JPA entities elsewhere in the codebase
 * ({@link com.ventourkids.features.parent.entity.ParentTripLink}, {@link
 * com.ventourkids.features.parent.entity.TripFieldGrant}, {@link
 * com.ventourkids.management.operationplan.entity.OperationVehicle}) that this class simply
 * wasn't using. Behavior is preserved exactly — see {@link #isTourParticipant} for one deliberate
 * asymmetry kept as-is from the original raw SQL.</p>
 */
@Service
@Transactional(readOnly = true)
public class IncidentAccessPolicyService {

    private static final Set<String> GLOBAL_VIEW_AUTHORITIES = Set.of(
            "INCIDENT_MANAGE",
            "TRACKING_INCIDENT_MANAGE",
            "ROLE_ADMIN",
            "ROLE_TOUR_MANAGER",
            "ROLE_TOUR_OPERATOR_STAFF");

    private static final String CAP_INCIDENT_REPORT = "INCIDENT_REPORT";
    private static final Set<AccompanyingParticipantRole> FIELD_TEACHER_ROLES = Set.of(
            AccompanyingParticipantRole.TEACHER,
            AccompanyingParticipantRole.HOMEROOM_TEACHER);

    private final OperationPlanRepository operationPlanRepository;
    private final ParentProfileRepository parentProfileRepository;
    private final ParentTripLinkRepository parentTripLinkRepository;
    private final TripFieldGrantRepository tripFieldGrantRepository;
    private final TourGuideProfileRepository tourGuideProfileRepository;
    private final OperationVehicleRepository operationVehicleRepository;
    private final BookingRosterAccompanyingRepository accompanyingRepository;
    private final SchoolTourAccessService schoolTourAccessService;

    public IncidentAccessPolicyService(
            OperationPlanRepository operationPlanRepository,
            ParentProfileRepository parentProfileRepository,
            ParentTripLinkRepository parentTripLinkRepository,
            TripFieldGrantRepository tripFieldGrantRepository,
            TourGuideProfileRepository tourGuideProfileRepository,
            OperationVehicleRepository operationVehicleRepository,
            BookingRosterAccompanyingRepository accompanyingRepository,
            SchoolTourAccessService schoolTourAccessService) {
        this.operationPlanRepository = operationPlanRepository;
        this.parentProfileRepository = parentProfileRepository;
        this.parentTripLinkRepository = parentTripLinkRepository;
        this.tripFieldGrantRepository = tripFieldGrantRepository;
        this.tourGuideProfileRepository = tourGuideProfileRepository;
        this.operationVehicleRepository = operationVehicleRepository;
        this.accompanyingRepository = accompanyingRepository;
        this.schoolTourAccessService = schoolTourAccessService;
    }

    public boolean canViewAnyTour() {
        return hasAnyAuthority(GLOBAL_VIEW_AUTHORITIES);
    }

    public void assertCanReportOnTour(UUID actorId, TourContext tour) {
        requireActor(actorId);
        if (tour == null || tour.bookingId() == null) {
            throw new AppException("INC_TOUR_REQUIRED", "Tour is required", HttpStatus.BAD_REQUEST);
        }
        if (canViewAnyTour() || isTourParticipant(actorId, tour)) {
            return;
        }
        throw new AppException(
                "INC_TOUR_FORBIDDEN",
                "You are not assigned to this tour and cannot report incidents for it",
                HttpStatus.FORBIDDEN);
    }

    /**
     * Field resolve: assigned Guide/Teacher (or reporter). Parents cannot resolve.
     */
    public void assertCanFieldResolve(UUID actorId, IncidentReport report) {
        requireActor(actorId);
        if (report == null) {
            throw new AppException("INC_NOT_FOUND", "Incident not found", HttpStatus.NOT_FOUND);
        }
        if (isParentOnlyViewer()) {
            throw new AppException(
                    "INC_TOUR_FORBIDDEN",
                    "You are not assigned to this tour and cannot resolve incidents for it",
                    HttpStatus.FORBIDDEN);
        }
        if (actorId.equals(report.getReporterId())) {
            return;
        }
        assertCanReportOnTour(actorId, new TourContext(report.getTourId(), report.getTourInstanceId(), false));
    }

    /**
     * New field reports are blocked once the operation plan is COMPLETED
     * (post-tour grace is view-only for guides/teachers).
     */
    public void assertCanCreateReportOnTour(UUID actorId, TourContext tour) {
        assertCanReportOnTour(actorId, tour);
        assertOperationPlanAllowsNewIncidents(tour);
    }

    private void assertOperationPlanAllowsNewIncidents(TourContext tour) {
        if (tour == null || tour.operationPlanId() == null) {
            return;
        }
        boolean completed = operationPlanRepository.findById(tour.operationPlanId())
                .map(plan -> plan.getStatus() == OperationPlanStatus.COMPLETED)
                .orElse(false);
        if (completed) {
            throw new AppException(
                    "INC_TOUR_COMPLETED",
                    "Cannot create incident reports after the tour is completed",
                    HttpStatus.CONFLICT);
        }
    }

    public void assertCanViewTour(UUID actorId, TourContext tour) {
        requireActor(actorId);
        if (tour == null || tour.bookingId() == null) {
            throw new AppException("INC_TOUR_REQUIRED", "Tour is required", HttpStatus.BAD_REQUEST);
        }
        if (canViewAnyTour()
                || isTourParticipant(actorId, tour)
                || isSchoolTourViewer(actorId, tour.operationPlanId(), tour.bookingId())) {
            return;
        }
        throw new AppException(
                "INC_TOUR_FORBIDDEN",
                "You are not allowed to view incidents for this tour",
                HttpStatus.FORBIDDEN);
    }

    public void assertCanViewIncident(UUID actorId, IncidentReport report) {
        requireActor(actorId);
        if (report == null) {
            throw new AppException("INC_NOT_FOUND", "Incident not found", HttpStatus.NOT_FOUND);
        }
        if (canViewAnyTour()) {
            return;
        }
        if (actorId.equals(report.getReporterId())) {
            return;
        }
        if (isSchoolTourViewer(actorId, report.getTourInstanceId(), report.getTourId())) {
            return;
        }
        TourContext tour = new TourContext(report.getTourId(), report.getTourInstanceId(), false);
        if (isTourParticipant(actorId, tour)) {
            // Parents may only see incidents that affect their linked child (or any on their tour
            // when no affected-student list is present).
            if (isParentOnlyViewer() && hasAffectedStudents(report)) {
                if (!parentLinkedToAnyAffectedStudent(
                        actorId, report.getTourInstanceId(), report.getTourId(), report.getAffectedStudentIds())) {
                    throw new AppException(
                            "INC_CHILD_FORBIDDEN",
                            "You can only view incidents related to your linked child",
                            HttpStatus.FORBIDDEN);
                }
            }
            return;
        }
        throw new AppException(
                "INC_VIEW_FORBIDDEN",
                "You are not allowed to view this incident",
                HttpStatus.FORBIDDEN);
    }

    public boolean isSchoolTourViewer(UUID actorId, UUID operationPlanId, UUID bookingId) {
        return schoolTourAccessService.canAccessIncidentTourAsSchoolRep(actorId, operationPlanId, bookingId);
    }

    /** True when actor may see live missing-student operational context. */
    public boolean canViewActiveMissingStudentContext(UUID actorId, IncidentReport report) {
        if (canViewAnyTour()) {
            return true;
        }
        if (report == null) {
            return false;
        }
        if (report.getStatus() == IncidentStatus.RESOLVED || report.getStatus() == IncidentStatus.CLOSED) {
            return false;
        }
        UUID planId = report.getTourInstanceId();
        return planId != null && (isAssignedGuideOnPlan(actorId, planId)
                || isFieldAdultOnPlan(actorId, planId)
                || isAssignedTeacherOnPlan(actorId, planId));
    }

    public void assertParentLinkedToStudent(UUID parentAccountId, UUID studentId, UUID operationPlanIdHint) {
        requireActor(parentAccountId);
        if (studentId == null) {
            throw new AppException("INC_STUDENT_REQUIRED", "Student is required", HttpStatus.BAD_REQUEST);
        }
        if (canViewAnyTour()) {
            return;
        }
        UUID parentProfileId = resolveParentProfileId(parentAccountId);
        boolean linked = parentTripLinkRepository.existsActiveForStudent(
                studentId, operationPlanIdHint, parentAccountId, parentProfileId);
        if (!linked) {
            throw new AppException(
                    "INC_CHILD_FORBIDDEN",
                    "You are not linked to this student",
                    HttpStatus.FORBIDDEN);
        }
    }

    public boolean isTourParticipant(UUID actorId, TourContext tour) {
        if (actorId == null || tour == null) {
            return false;
        }
        UUID operationPlanId = tour.operationPlanId();
        UUID bookingId = tour.bookingId();

        if (operationPlanId != null) {
            if (isFieldAdultOnPlan(actorId, operationPlanId)
                    || isAssignedGuideOnPlan(actorId, operationPlanId)
                    || isAssignedTeacherOnPlan(actorId, operationPlanId)) {
                return true;
            }
        }

        // Fallback when only booking id is known (pre-op-plan edge cases).
        if (bookingId != null) {
            UUID planId = operationPlanRepository.findByBookingId(bookingId)
                    .map(OperationPlan::getId)
                    .orElse(null);
            if (planId == null) {
                return false;
            }
            if (isFieldAdultOnPlan(actorId, planId) || isAssignedTeacherOnPlan(actorId, planId)) {
                return true;
            }
            UUID parentProfileId = resolveParentProfileId(actorId);
            if (parentTripLinkRepository.existsActiveForOperationPlan(planId, actorId, parentProfileId)) {
                return true;
            }
            // Preserved from the original raw SQL (booking-id fallback branch): unlike
            // isAssignedGuideOnPlan() above, this check does NOT require
            // COALESCE(guide.status,'ACTIVE')='ACTIVE' — an existing asymmetry, not something this
            // migration should silently "fix". Kept identical on purpose.
            return tourGuideProfileRepository.findByAccount_Id(actorId)
                    .map(profile -> operationVehicleRepository
                            .existsByOperationPlanIdAndTourGuideProfileId(planId, profile.getId()))
                    .orElse(false);
        }
        return false;
    }

    /** Sensitive missing-student context is visible only while field response is active. */
    public void assertCanViewActiveMissingStudentContext(UUID actorId, IncidentReport report) {
        if (canViewActiveMissingStudentContext(actorId, report)) {
            return;
        }
        if (report.getStatus() == IncidentStatus.RESOLVED || report.getStatus() == IncidentStatus.CLOSED) {
            throw new AppException("INC_CONTEXT_CLOSED", "Missing-student location context is no longer available",
                    HttpStatus.FORBIDDEN);
        }
        throw new AppException("INC_CONTEXT_FORBIDDEN", "You are not an active field participant for this incident",
                HttpStatus.FORBIDDEN);
    }

    private boolean isFieldAdultOnPlan(UUID actorId, UUID operationPlanId) {
        return tripFieldGrantRepository.hasActiveCapability(actorId, operationPlanId, CAP_INCIDENT_REPORT, Instant.now());
    }

    private boolean isAssignedTeacherOnPlan(UUID actorId, UUID operationPlanId) {
        if (actorId == null || operationPlanId == null || accompanyingRepository == null) {
            return false;
        }
        return accompanyingRepository.existsByOperationPlan_IdAndAccountIdAndRosterStatusAndParticipantRoleIn(
                operationPlanId,
                actorId,
                AccompanyingRosterStatus.ACTIVE,
                FIELD_TEACHER_ROLES);
    }

    private boolean isAssignedGuideOnPlan(UUID actorId, UUID operationPlanId) {
        return tourGuideProfileRepository.findByAccount_Id(actorId)
                .filter(profile -> profile.getStatus() == null || profile.getStatus() == TourGuideStatus.ACTIVE)
                .map(profile -> operationVehicleRepository
                        .existsByOperationPlanIdAndTourGuideProfileId(operationPlanId, profile.getId()))
                .orElse(false);
    }

    /** Parents may see a status summary, never live search / coordinates. */
    public boolean isParentRestrictedViewer() {
        return isParentOnlyViewer();
    }

    private boolean isParentOnlyViewer() {
        // Pure parent (incl. accompanying parent): always child/tour-scoped list, even if
        // roles.permissions was mis-seeded with INCIDENT_VIEW.
        if (hasAuthority("ROLE_PARENT")
                && !hasAuthority("ROLE_TEACHER")
                && !hasAuthority("ROLE_TOUR_GUIDE")
                && !hasAuthority("ROLE_TOUR_MANAGER")
                && !hasAuthority("ROLE_TOUR_OPERATOR_STAFF")
                && !hasAuthority("ROLE_ADMIN")
                && !hasAuthority("ROLE_SCHOOL_REPRESENTATIVE")) {
            return true;
        }
        return hasAuthority("INCIDENT_VIEW_CHILD")
                && !hasAuthority("INCIDENT_VIEW")
                && !hasAuthority("INCIDENT_MANAGE");
    }

    /**
     * Tour incident list for parent-only viewers:
     * <ul>
     *   <li>General tour/vehicle incidents (no affected students) — visible (e.g. delay).</li>
     *   <li>Named students — only if the parent is linked to at least one of them.</li>
     * </ul>
     */
    public boolean isVisibleOnParentTourList(UUID parentAccountId, IncidentReport report) {
        if (parentAccountId == null || report == null) {
            return false;
        }
        if (!hasAffectedStudents(report)) {
            return true;
        }
        return parentLinkedToAnyAffectedStudent(
                parentAccountId,
                report.getTourInstanceId(),
                report.getTourId(),
                report.getAffectedStudentIds());
    }

    private boolean hasAffectedStudents(IncidentReport report) {
        String raw = report.getAffectedStudentIds();
        return raw != null && !raw.isBlank() && !"[]".equals(raw.trim());
    }

    private boolean parentLinkedToAnyAffectedStudent(
            UUID parentAccountId,
            UUID operationPlanId,
            UUID bookingId,
            String affectedStudentIdsJson) {
        if (affectedStudentIdsJson == null || affectedStudentIdsJson.isBlank()) {
            return true;
        }
        UUID parentProfileId = resolveParentProfileId(parentAccountId);
        return parentTripLinkRepository.existsActiveForAnyAffectedStudent(
                parentAccountId, parentProfileId, operationPlanId, bookingId, affectedStudentIdsJson);
    }

    private UUID resolveParentProfileId(UUID accountId) {
        return parentProfileRepository.findByAccount_Id(accountId).map(ParentProfile::getId).orElse(null);
    }

    private void requireActor(UUID actorId) {
        if (actorId == null) {
            throw new AppException("INC_UNAUTHORIZED", "Authenticated actor is required", HttpStatus.UNAUTHORIZED);
        }
    }

    private boolean hasAuthority(String authority) {
        return hasAnyAuthority(Set.of(authority));
    }

    private boolean hasAnyAuthority(Set<String> required) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return false;
        }
        Collection<? extends GrantedAuthority> authorities = authentication.getAuthorities();
        if (authorities == null) {
            return false;
        }
        return authorities.stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(required::contains);
    }
}
