package com.ventourkids.features.incident.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.service.SchoolTourAccessService;
import com.ventourkids.features.incident.entity.IncidentReport;
import com.ventourkids.features.incident.entity.IncidentStatus;
import com.ventourkids.features.incident.service.IncidentTourContextResolver.TourContext;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

    private final JdbcTemplate jdbcTemplate;
    private final SchoolTourAccessService schoolTourAccessService;

    public IncidentAccessPolicyService(
            JdbcTemplate jdbcTemplate,
            SchoolTourAccessService schoolTourAccessService) {
        this.jdbcTemplate = jdbcTemplate;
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
        String status = jdbcTemplate.query(
                "SELECT status FROM operation_plans WHERE id = ?",
                rs -> rs.next() ? rs.getString(1) : null,
                tour.operationPlanId());
        if (status != null && "COMPLETED".equalsIgnoreCase(status.trim())) {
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
        return planId != null && (isAssignedGuideOnPlan(actorId, planId) || isFieldAdultOnPlan(actorId, planId));
    }

    public void assertParentLinkedToStudent(UUID parentAccountId, UUID studentId, UUID operationPlanIdHint) {
        requireActor(parentAccountId);
        if (studentId == null) {
            throw new AppException("INC_STUDENT_REQUIRED", "Student is required", HttpStatus.BAD_REQUEST);
        }
        if (canViewAnyTour()) {
            return;
        }
        Boolean linked = jdbcTemplate.queryForObject("""
                SELECT EXISTS (
                    SELECT 1
                    FROM parent_links pl
                    WHERE pl.roster_student_id = ?
                      AND pl.status = 'ACTIVE'
                      AND (pl.expires_at IS NULL OR pl.expires_at > now())
                      AND (?::uuid IS NULL OR pl.operation_plan_id = ?::uuid)
                      AND (
                            pl.parent_user_id = ?
                         OR pl.parent_profile_id IN (
                                SELECT up.id
                                FROM user_profiles up
                                WHERE up.account_id = ?
                                  AND up.role_type = 'PARENT'
                            )
                      )
                )
                """,
                Boolean.class,
                studentId,
                operationPlanIdHint,
                operationPlanIdHint,
                parentAccountId,
                parentAccountId);
        if (!Boolean.TRUE.equals(linked)) {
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
                    || isAssignedGuideOnPlan(actorId, operationPlanId)) {
                return true;
            }
        }

        // Fallback when only booking id is known (pre-op-plan edge cases).
        if (bookingId != null) {
            Boolean match = jdbcTemplate.queryForObject("""
                    SELECT EXISTS (
                        SELECT 1
                        FROM operation_plans op
                        WHERE op.booking_id = ?
                          AND (
                                EXISTS (
                                    SELECT 1 FROM trip_field_grants tfg
                                    WHERE tfg.operation_plan_id = op.id AND tfg.account_id = ?
                                      AND tfg.status = 'ACTIVE'
                                      AND (tfg.expires_at IS NULL OR tfg.expires_at > now())
                                      AND tfg.capabilities::text LIKE '%INCIDENT_REPORT%'
                                )
                             OR EXISTS (
                                    SELECT 1
                                    FROM parent_links pl
                                    WHERE pl.operation_plan_id = op.id
                                      AND pl.status = 'ACTIVE'
                                      AND (pl.expires_at IS NULL OR pl.expires_at > now())
                                      AND (
                                            pl.parent_user_id = ?
                                         OR pl.parent_profile_id IN (
                                                SELECT up.id FROM user_profiles up
                                                WHERE up.account_id = ? AND up.role_type = 'PARENT'
                                            )
                                      )
                                )
                             OR EXISTS (
                                    SELECT 1
                                    FROM operation_vehicles ov
                                    JOIN user_profiles guide ON guide.id = ov.tour_guide_profile_id
                                    WHERE ov.operation_plan_id = op.id
                                      AND guide.account_id = ?
                                      AND guide.role_type = 'TOUR_GUIDE'
                                )
                          )
                    )
                    """,
                    Boolean.class,
                    bookingId,
                    actorId,
                    actorId,
                    actorId,
                    actorId);
            return Boolean.TRUE.equals(match);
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
        Boolean match = jdbcTemplate.queryForObject("""
                SELECT EXISTS (
                    SELECT 1
                    FROM trip_field_grants tfg
                    WHERE tfg.operation_plan_id = ? AND tfg.account_id = ?
                      AND tfg.status = 'ACTIVE'
                      AND (tfg.expires_at IS NULL OR tfg.expires_at > now())
                      AND tfg.capabilities::text LIKE '%INCIDENT_REPORT%'
                )
                """,
                Boolean.class,
                operationPlanId, actorId);
        return Boolean.TRUE.equals(match);
    }

    private boolean isAssignedGuideOnPlan(UUID actorId, UUID operationPlanId) {
        Boolean match = jdbcTemplate.queryForObject("""
                SELECT EXISTS (
                    SELECT 1
                    FROM operation_vehicles ov
                    JOIN user_profiles guide ON guide.id = ov.tour_guide_profile_id
                    WHERE ov.operation_plan_id = ?
                      AND guide.account_id = ?
                      AND guide.role_type = 'TOUR_GUIDE'
                      AND COALESCE(guide.status, 'ACTIVE') = 'ACTIVE'
                )
                """,
                Boolean.class,
                operationPlanId,
                actorId);
        return Boolean.TRUE.equals(match);
    }

    private boolean hasActiveParentLinkOnPlan(UUID actorId, UUID operationPlanId) {
        Boolean match = jdbcTemplate.queryForObject("""
                SELECT EXISTS (
                    SELECT 1
                    FROM parent_links pl
                    WHERE pl.operation_plan_id = ?
                      AND pl.status = 'ACTIVE'
                      AND (pl.expires_at IS NULL OR pl.expires_at > now())
                      AND (
                            pl.parent_user_id = ?
                         OR pl.parent_profile_id IN (
                                SELECT up.id
                                FROM user_profiles up
                                WHERE up.account_id = ?
                                  AND up.role_type = 'PARENT'
                            )
                      )
                )
                """,
                Boolean.class,
                operationPlanId,
                actorId,
                actorId);
        return Boolean.TRUE.equals(match);
    }

    private boolean isParentOnlyViewer() {
        return hasAuthority("INCIDENT_VIEW_CHILD")
                && !hasAuthority("INCIDENT_VIEW")
                && !hasAuthority("INCIDENT_MANAGE");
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
        Boolean match = jdbcTemplate.queryForObject("""
                SELECT EXISTS (
                    SELECT 1
                    FROM parent_links pl
                    WHERE pl.status = 'ACTIVE'
                      AND (pl.expires_at IS NULL OR pl.expires_at > now())
                      AND (
                            pl.parent_user_id = ?
                         OR pl.parent_profile_id IN (
                                SELECT up.id FROM user_profiles up
                                WHERE up.account_id = ? AND up.role_type = 'PARENT'
                            )
                      )
                      AND (
                            (?::uuid IS NOT NULL AND pl.operation_plan_id = ?::uuid)
                         OR (
                                ?::uuid IS NOT NULL
                            AND pl.operation_plan_id IN (
                                    SELECT op.id FROM operation_plans op WHERE op.booking_id = ?::uuid
                                )
                            )
                      )
                      AND pl.roster_student_id::text IN (
                            SELECT jsonb_array_elements_text(?::jsonb)
                      )
                )
                """,
                Boolean.class,
                parentAccountId,
                parentAccountId,
                operationPlanId,
                operationPlanId,
                bookingId,
                bookingId,
                affectedStudentIdsJson);
        return Boolean.TRUE.equals(match);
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
