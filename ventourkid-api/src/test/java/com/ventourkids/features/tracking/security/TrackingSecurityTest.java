package com.ventourkids.features.tracking.security;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.entity.AssignmentTargetType;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import com.ventourkids.features.tracking.repository.TrackingOperationAccessRepository;
import com.ventourkids.features.tracking.service.TrackingErrorCodes;
import com.ventourkids.features.tracking.service.TrackingScopeService;
import com.ventourkids.features.tracking.service.TrackingVisibilityService;
import com.ventourkids.features.tracking.testutil.TelemetryTestFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Security test matrix cho hệ thống GPS Tracking.
 *
 * Bao phủ roadmap §7 line 114:
 * - Cross-plan IDOR: user không xem được plan không thuộc scope
 * - Parent isolation: parent A không xem con của parent B
 * - School rep isolation: không xem trường khác
 * - Admin restriction: admin không nhận tọa độ
 * - Role enforcement: role sai bị từ chối đúng HTTP code
 * - Raw telemetry access: chỉ TOUR_MANAGER với reason
 * - Selected-student: chỉ khi có consent + authorization + ownChild
 */
@DisplayName("Tracking Security Matrix")
class TrackingSecurityTest {

    // ── Shared infrastructure ────────────────────────────────────────────────────

    private final TrackingVisibilityService visibilityService = new TrackingVisibilityService();

    private TrackerAssignmentRepository assignmentRepository;
    private TrackingOperationAccessRepository accessRepository;
    private TrackingScopeService scopeService;

    private static final UUID PLAN_A = UUID.randomUUID();
    private static final UUID PLAN_B = UUID.randomUUID();
    private static final UUID STUDENT_A = UUID.randomUUID();
    private static final UUID STUDENT_B = UUID.randomUUID();
    private static final UUID PARENT_A = UUID.randomUUID();
    private static final UUID PARENT_B = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        assignmentRepository = mock(TrackerAssignmentRepository.class);
        accessRepository = mock(TrackingOperationAccessRepository.class);
        scopeService = new TrackingScopeService(assignmentRepository, accessRepository);
    }

    // ══════════════════════════════════════════════════════════════════════════════
    // 1. PARENT ISOLATION
    // ══════════════════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("1. Parent Isolation")
    class ParentIsolation {

        @Test
        @DisplayName("Parent cannot view vehicle location outside linked-child tour scope")
        void parentCannotViewVehicleLocationOutsideLinkedChildTourScope() {
            assertThatThrownBy(() -> visibilityService.assertParentVehicleScope(false))
                    .isInstanceOfSatisfying(AppException.class, ex -> {
                        assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                        assertThat(ex.getCode()).isEqualTo(TrackingErrorCodes.LOCATION_SCOPE_DENIED);
                    });
        }

        @Test
        @DisplayName("Parent can view vehicle location when child is in that tour")
        void parentCanViewVehicleLocationWhenChildInTour() {
            // assertParentVehicleScope(true) must not throw
            visibilityService.assertParentVehicleScope(true);
        }

        @Test
        @DisplayName("Parent A cannot view operation plan of a different tour (cross-plan IDOR)")
        void parentACrossplanIdorDenied() {
            Authentication parentA = TelemetryTestFactory.parentAuth(PARENT_A);

            // Parent A only has access to PLAN_A
            when(accessRepository.hasOperationAccess(any(), eq(PLAN_A))).thenReturn(true);
            when(accessRepository.hasOperationAccess(any(), eq(PLAN_B))).thenReturn(false);

            assertThat(scopeService.canViewOperationPlanLocations(parentA, PLAN_A)).isTrue();
            assertThat(scopeService.canViewOperationPlanLocations(parentA, PLAN_B)).isFalse();
        }

        @Test
        @DisplayName("Parent B cannot view assignment scoped to Parent A's tour")
        void parentBCannotViewParentAsTourAssignments() {
            Authentication parentB = TelemetryTestFactory.parentAuth(PARENT_B);
            UUID assignmentId = UUID.randomUUID();

            TrackerAssignment assignment = TelemetryTestFactory.vehicleAssignment(PLAN_A);

            when(assignmentRepository.findById(assignmentId)).thenReturn(Optional.of(assignment));
            // Parent B has access to PLAN_B, not PLAN_A
            when(accessRepository.hasOperationAccess(any(), eq(PLAN_A))).thenReturn(false);
            when(accessRepository.visibleVehicleAssignments(any(), eq(PLAN_A))).thenReturn(Set.of());

            assertThat(scopeService.canViewVehicleLocation(parentB, PLAN_A, assignmentId)).isFalse();
        }

        @Test
        @DisplayName("Parent cannot view selected-student location without INDIVIDUAL_TRACKER consent")
        void parentCannotViewSelectedStudentWithoutConsent() {
            Authentication parentA = TelemetryTestFactory.parentAuth(PARENT_A);
            UUID studentId = STUDENT_A;

            TrackerAssignment assignment = TelemetryTestFactory.selectedStudentAssignment(
                    PLAN_A, studentId, true, "safety reason");

            when(assignmentRepository.findByRosterStudentIdAndOperationPlanIdAndActiveTrue(studentId, PLAN_A))
                    .thenReturn(Optional.of(assignment));
            when(accessRepository.hasOperationAccess(any(), eq(PLAN_A))).thenReturn(true);
            // Consent NOT granted
            when(accessRepository.hasIndividualTrackerConsent(PLAN_A, studentId)).thenReturn(false);

            assertThat(scopeService.canViewSelectedStudentLatest(parentA, PLAN_A, studentId)).isFalse();
        }

        @Test
        @DisplayName("Parent A cannot view selected-student location of another parent's child")
        void parentACannotViewOtherChildSelectedStudent() {
            Authentication parentA = TelemetryTestFactory.parentAuth(PARENT_A);
            UUID otherStudentId = STUDENT_B;

            TrackerAssignment assignment = TelemetryTestFactory.selectedStudentAssignment(
                    PLAN_A, otherStudentId, true, "safety reason");

            when(assignmentRepository.findByRosterStudentIdAndOperationPlanIdAndActiveTrue(otherStudentId, PLAN_A))
                    .thenReturn(Optional.of(assignment));
            when(accessRepository.hasOperationAccess(any(), eq(PLAN_A))).thenReturn(true);
            when(accessRepository.hasIndividualTrackerConsent(PLAN_A, otherStudentId)).thenReturn(true);
            // Parent A does NOT own Student B
            when(accessRepository.parentOwnsRosterStudent(PARENT_A, PLAN_A, otherStudentId)).thenReturn(false);

            assertThat(scopeService.canViewSelectedStudentLatest(parentA, PLAN_A, otherStudentId)).isFalse();
        }

        @Test
        @DisplayName("Parent can view own child's selected-student location with consent and reason")
        void parentCanViewOwnChildSelectedStudentWhenConsentAndReason() {
            Authentication parentA = TelemetryTestFactory.parentAuth(PARENT_A);
            UUID studentId = STUDENT_A;

            TrackerAssignment assignment = TelemetryTestFactory.selectedStudentAssignment(
                    PLAN_A, studentId, true, "medical-monitoring");
            assignment.setRosterStudentId(studentId);

            when(assignmentRepository.findByRosterStudentIdAndOperationPlanIdAndActiveTrue(studentId, PLAN_A))
                    .thenReturn(Optional.of(assignment));
            when(accessRepository.hasOperationAccess(any(), eq(PLAN_A))).thenReturn(true);
            when(accessRepository.hasIndividualTrackerConsent(PLAN_A, studentId)).thenReturn(true);
            when(accessRepository.parentOwnsRosterStudent(PARENT_A, PLAN_A, studentId)).thenReturn(true);

            assertThat(scopeService.canViewSelectedStudentLatest(parentA, PLAN_A, studentId)).isTrue();
        }

        @Test
        @DisplayName("Parent cannot view selected-student trail without reason parameter")
        void parentCannotViewSelectedStudentTrailWithoutReason() {
            Authentication parentA = TelemetryTestFactory.parentAuth(PARENT_A);
            boolean reasonPresent = false;

            assertThat(scopeService.canViewSelectedStudentTrail(parentA, PLAN_A, STUDENT_A, reasonPresent)).isFalse();
        }
    }

    // ══════════════════════════════════════════════════════════════════════════════
    // 2. SCHOOL REPRESENTATIVE ISOLATION
    // ══════════════════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("2. School Representative Isolation")
    class SchoolRepIsolation {

        @Test
        @DisplayName("School rep cannot view operation plan of a different school (cross-plan IDOR)")
        void schoolRepCrossplanIdorDenied() {
            Authentication schoolRepSchoolA = TelemetryTestFactory.authWithRole("SCHOOL_REPRESENTATIVE");

            when(accessRepository.hasOperationAccess(any(), eq(PLAN_A))).thenReturn(true);
            when(accessRepository.hasOperationAccess(any(), eq(PLAN_B))).thenReturn(false);

            assertThat(scopeService.canViewOperationPlanLocations(schoolRepSchoolA, PLAN_A)).isTrue();
            assertThat(scopeService.canViewOperationPlanLocations(schoolRepSchoolA, PLAN_B)).isFalse();
        }

        @Test
        @DisplayName("School rep cannot access raw telemetry (TOUR_MANAGER only)")
        void schoolRepCannotAccessRawTelemetry() {
            Authentication schoolRep = TelemetryTestFactory.authWithRole("SCHOOL_REPRESENTATIVE");

            when(accessRepository.hasOperationAccess(any(), eq(PLAN_A))).thenReturn(true);

            // Even with reason present, school rep cannot access raw telemetry
            assertThat(scopeService.canViewRawTelemetry(schoolRep, PLAN_A, true)).isFalse();
        }

        @Test
        @DisplayName("School rep can view vehicle locations within their school's tour")
        void schoolRepCanViewVehicleLocationsInOwnTour() {
            Authentication schoolRep = TelemetryTestFactory.authWithRole("SCHOOL_REPRESENTATIVE");
            UUID assignmentId = UUID.randomUUID();
            TrackerAssignment assignment = TelemetryTestFactory.vehicleAssignment(PLAN_A);

            when(assignmentRepository.findById(assignmentId)).thenReturn(Optional.of(assignment));
            when(accessRepository.visibleVehicleAssignments(any(), eq(PLAN_A))).thenReturn(Set.of(assignmentId));

            assertThat(scopeService.canViewVehicleLocation(schoolRep, PLAN_A, assignmentId)).isTrue();
        }
    }

    // ══════════════════════════════════════════════════════════════════════════════
    // 3. ADMIN RESTRICTIONS
    // ══════════════════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("3. Admin Cannot View Live Tracking")
    class AdminRestrictions {

        @Test
        @DisplayName("Admin role is not in TRACKING_ROLES that receive operation plan access")
        void adminHasNoOperationPlanAccess() {
            Authentication admin = TelemetryTestFactory.authWithRole("ADMIN");

            // Admin does not appear in TrackingPrincipal TRACKING_ROLES that grant operation scope
            // scopeService.principal() returns ADMIN role but accessRepository gates them
            when(accessRepository.hasOperationAccess(any(), eq(PLAN_A))).thenReturn(false);

            assertThat(scopeService.canViewOperationPlanLocations(admin, PLAN_A)).isFalse();
        }

        @Test
        @DisplayName("Admin cannot view raw telemetry (TOUR_MANAGER only)")
        void adminCannotViewRawTelemetry() {
            Authentication admin = TelemetryTestFactory.authWithRole("ADMIN");

            assertThat(scopeService.canViewRawTelemetry(admin, PLAN_A, true)).isFalse();
        }

        @Test
        @DisplayName("Admin cannot view selected-student location")
        void adminCannotViewSelectedStudentLocation() {
            Authentication admin = TelemetryTestFactory.authWithRole("ADMIN");

            TrackerAssignment assignment = TelemetryTestFactory.selectedStudentAssignment(
                    PLAN_A, STUDENT_A, true, "reason");
            when(assignmentRepository.findByRosterStudentIdAndOperationPlanIdAndActiveTrue(STUDENT_A, PLAN_A))
                    .thenReturn(Optional.of(assignment));
            when(accessRepository.hasOperationAccess(any(), eq(PLAN_A))).thenReturn(false);
            when(accessRepository.hasIndividualTrackerConsent(PLAN_A, STUDENT_A)).thenReturn(true);

            assertThat(scopeService.canViewSelectedStudentLatest(admin, PLAN_A, STUDENT_A)).isFalse();
        }
    }

    // ══════════════════════════════════════════════════════════════════════════════
    // 4. RAW TELEMETRY ACCESS
    // ══════════════════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("4. Raw Telemetry Access Control")
    class RawTelemetryAccess {

        @Test
        @DisplayName("TOUR_MANAGER with reason and operation access can view raw telemetry")
        void managerWithReasonCanViewRawTelemetry() {
            Authentication manager = TelemetryTestFactory.managerAuth(UUID.randomUUID());

            when(accessRepository.hasOperationAccess(any(), eq(PLAN_A))).thenReturn(true);

            assertThat(scopeService.canViewRawTelemetry(manager, PLAN_A, true)).isTrue();
        }

        @Test
        @DisplayName("TOUR_MANAGER without reason is denied raw telemetry")
        void managerWithoutReasonDeniedRawTelemetry() {
            Authentication manager = TelemetryTestFactory.managerAuth(UUID.randomUUID());

            when(accessRepository.hasOperationAccess(any(), eq(PLAN_A))).thenReturn(true);

            assertThat(scopeService.canViewRawTelemetry(manager, PLAN_A, false)).isFalse();
        }

        @Test
        @DisplayName("TOUR_MANAGER without plan access is denied raw telemetry")
        void managerWithoutPlanAccessDeniedRawTelemetry() {
            Authentication manager = TelemetryTestFactory.managerAuth(UUID.randomUUID());

            when(accessRepository.hasOperationAccess(any(), eq(PLAN_A))).thenReturn(false);

            assertThat(scopeService.canViewRawTelemetry(manager, PLAN_A, true)).isFalse();
        }

        @Test
        @DisplayName("Raw telemetry requires audit reason — assertPreciseTelemetryAllowed throws without reason")
        void rawTelemetryThrowsWithoutReason() {
            assertThatThrownBy(() -> visibilityService.assertPreciseTelemetryAllowed(true, false))
                    .isInstanceOfSatisfying(AppException.class, ex -> {
                        assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                        assertThat(ex.getCode()).isEqualTo(TrackingErrorCodes.AUDIT_REASON_REQUIRED);
                    });
        }

        @Test
        @DisplayName("Raw telemetry throws FORBIDDEN when access not allowed even with reason")
        void rawTelemetryThrowsForbiddenWhenNotAllowed() {
            assertThatThrownBy(() -> visibilityService.assertPreciseTelemetryAllowed(false, true))
                    .isInstanceOfSatisfying(AppException.class, ex ->
                            assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
        }

        @Test
        @DisplayName("TOUR_GUIDE cannot access raw telemetry (TOUR_MANAGER only)")
        void guideCannotAccessRawTelemetry() {
            Authentication guide = TelemetryTestFactory.authWithRole("TOUR_GUIDE");

            when(accessRepository.hasOperationAccess(any(), eq(PLAN_A))).thenReturn(true);

            assertThat(scopeService.canViewRawTelemetry(guide, PLAN_A, true)).isFalse();
        }

        @Test
        @DisplayName("TOUR_OPERATOR_STAFF cannot access raw telemetry")
        void operatorCannotAccessRawTelemetry() {
            Authentication operator = TelemetryTestFactory.authWithRole("TOUR_OPERATOR_STAFF");

            when(accessRepository.hasOperationAccess(any(), eq(PLAN_A))).thenReturn(true);

            assertThat(scopeService.canViewRawTelemetry(operator, PLAN_A, true)).isFalse();
        }
    }

    // ══════════════════════════════════════════════════════════════════════════════
    // 5. ROLE ENFORCEMENT — RESTRICTED ROLES
    // ══════════════════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("5. Restricted Roles Cannot Access GPS Data")
    class RestrictedRoles {

        @Test
        @DisplayName("SALES_STAFF cannot view selected child GPS")
        void salesStaffCannotViewSelectedChildGps() {
            assertThatThrownBy(() -> visibilityService.assertSalesStaffCannotViewSelectedChildGps("SALES_STAFF"))
                    .isInstanceOfSatisfying(AppException.class, ex -> {
                        assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                        assertThat(ex.getCode()).isEqualTo(TrackingErrorCodes.LOCATION_SCOPE_DENIED);
                    });
        }

        @Test
        @DisplayName("ROLE_SALES_STAFF (with prefix) also denied")
        void salesStaffWithPrefixDenied() {
            assertThatThrownBy(() -> visibilityService.assertSalesStaffCannotViewSelectedChildGps("ROLE_SALES_STAFF"))
                    .isInstanceOfSatisfying(AppException.class, ex ->
                            assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
        }

        @Test
        @DisplayName("Unauthenticated user cannot view any operation plan")
        void unauthenticatedUserDenied() {
            assertThat(scopeService.canViewOperationPlanLocations(null, PLAN_A)).isFalse();
        }

        @Test
        @DisplayName("Unknown role not in TRACKING_ROLES gets no operation access")
        void unknownRoleDenied() {
            Authentication unknown = TelemetryTestFactory.authWithRole("CONTENT_WRITER");

            // TrackingPrincipal.from() returns empty because CONTENT_WRITER not in TRACKING_ROLES
            assertThat(scopeService.canViewOperationPlanLocations(unknown, PLAN_A)).isFalse();
        }
    }

    // ══════════════════════════════════════════════════════════════════════════════
    // 6. SELECTED-STUDENT SCOPE (INDIVIDUAL_TRACKER CONSENT)
    // ══════════════════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("6. Selected-Student Scope and Consent")
    class SelectedStudentScope {

        @Test
        @DisplayName("TOUR_GUIDE can view selected-student when school authorized and reason present")
        void guideCanViewSelectedStudentWhenAuthorized() {
            Authentication guide = TelemetryTestFactory.authWithRole("TOUR_GUIDE");
            UUID studentId = STUDENT_A;

            TrackerAssignment assignment = TelemetryTestFactory.selectedStudentAssignment(
                    PLAN_A, studentId, true, "safety-critical");
            assignment.setRosterStudentId(studentId);

            when(assignmentRepository.findByRosterStudentIdAndOperationPlanIdAndActiveTrue(studentId, PLAN_A))
                    .thenReturn(Optional.of(assignment));
            when(accessRepository.hasOperationAccess(any(), eq(PLAN_A))).thenReturn(true);
            when(accessRepository.hasIndividualTrackerConsent(PLAN_A, studentId)).thenReturn(true);

            assertThat(scopeService.canViewSelectedStudentLatest(guide, PLAN_A, studentId)).isTrue();
        }

        @Test
        @DisplayName("Guide cannot view selected-student when school authorization not confirmed")
        void guideCannotViewSelectedStudentWithoutSchoolAuth() {
            Authentication guide = TelemetryTestFactory.authWithRole("TOUR_GUIDE");
            UUID studentId = STUDENT_A;

            // schoolConfirmedAuthorization = false
            TrackerAssignment assignment = TelemetryTestFactory.selectedStudentAssignment(
                    PLAN_A, studentId, false, "reason");
            assignment.setRosterStudentId(studentId);

            when(assignmentRepository.findByRosterStudentIdAndOperationPlanIdAndActiveTrue(studentId, PLAN_A))
                    .thenReturn(Optional.of(assignment));
            when(accessRepository.hasOperationAccess(any(), eq(PLAN_A))).thenReturn(true);
            when(accessRepository.hasIndividualTrackerConsent(PLAN_A, studentId)).thenReturn(true);

            assertThat(scopeService.canViewSelectedStudentLatest(guide, PLAN_A, studentId)).isFalse();
        }

        @Test
        @DisplayName("Selected-student assignment with null operationPlanId is denied")
        void selectedStudentWithNullPlanDenied() {
            assertThat(scopeService.canViewSelectedStudentLatest(
                    TelemetryTestFactory.authWithRole("TOUR_GUIDE"), null, STUDENT_A)).isFalse();
        }

        @Test
        @DisplayName("Vehicle assignment (non-student) is denied via canViewSelectedStudentLatest")
        void vehicleAssignmentDeniedViaStudentScope() {
            Authentication guide = TelemetryTestFactory.authWithRole("TOUR_GUIDE");

            // No selected-student assignment found
            when(assignmentRepository.findByRosterStudentIdAndOperationPlanIdAndActiveTrue(STUDENT_A, PLAN_A))
                    .thenReturn(Optional.empty());
            when(assignmentRepository.findByTargetTypeAndTargetIdAndOperationPlanIdAndActiveTrue(
                    AssignmentTargetType.SELECTED_STUDENT, STUDENT_A, PLAN_A))
                    .thenReturn(Optional.empty());

            assertThat(scopeService.canViewSelectedStudentLatest(guide, PLAN_A, STUDENT_A)).isFalse();
        }

        @Test
        @DisplayName("assertParentSelectedStudentScope — all conditions must be true")
        void assertParentSelectedStudentScope_allMustBeTrue() {
            // Only fully satisfied call should pass
            visibilityService.assertParentSelectedStudentScope(true, true, true, true);

            // Any false → FORBIDDEN
            assertThatThrownBy(() ->
                    visibilityService.assertParentSelectedStudentScope(false, true, true, true))
                    .isInstanceOf(AppException.class);

            assertThatThrownBy(() ->
                    visibilityService.assertParentSelectedStudentScope(true, false, true, true))
                    .isInstanceOf(AppException.class);

            assertThatThrownBy(() ->
                    visibilityService.assertParentSelectedStudentScope(true, true, false, true))
                    .isInstanceOf(AppException.class);

            assertThatThrownBy(() ->
                    visibilityService.assertParentSelectedStudentScope(true, true, true, false))
                    .isInstanceOf(AppException.class);
        }
    }

    // ══════════════════════════════════════════════════════════════════════════════
    // 7. CROSS-PLAN IDOR — ASSIGNMENT SCOPE ENFORCEMENT
    // ══════════════════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("7. Cross-plan IDOR — Assignment Scope")
    class CrossPlanIdorAssignment {

        @Test
        @DisplayName("canViewVehicleLocation rejects assignment from a different plan (IDOR)")
        void assignmentFromDifferentPlanRejected() {
            Authentication manager = TelemetryTestFactory.managerAuth(UUID.randomUUID());
            UUID assignmentId = UUID.randomUUID();

            // Assignment belongs to PLAN_A but caller passes PLAN_B
            TrackerAssignment assignment = TelemetryTestFactory.vehicleAssignment(PLAN_A);

            when(assignmentRepository.findById(assignmentId)).thenReturn(Optional.of(assignment));
            when(accessRepository.visibleVehicleAssignments(any(), eq(PLAN_B))).thenReturn(Set.of(assignmentId));

            // Even if caller has PLAN_B access, assignment is from PLAN_A → denied
            assertThat(scopeService.canViewVehicleLocation(manager, PLAN_B, assignmentId)).isFalse();
        }

        @Test
        @DisplayName("canViewVehicleLocation rejects inactive assignment")
        void inactiveAssignmentRejected() {
            Authentication manager = TelemetryTestFactory.managerAuth(UUID.randomUUID());
            UUID assignmentId = UUID.randomUUID();

            TrackerAssignment assignment = TelemetryTestFactory.vehicleAssignment(PLAN_A);
            assignment.setActive(false);

            when(assignmentRepository.findById(assignmentId)).thenReturn(Optional.of(assignment));

            assertThat(scopeService.canViewVehicleLocation(manager, PLAN_A, assignmentId)).isFalse();
        }

        @Test
        @DisplayName("canViewVehicleLocation rejects SELECTED_STUDENT assignment via vehicle endpoint (type-guard)")
        void selectedStudentAssignmentRejectedViaVehicleEndpoint() {
            Authentication manager = TelemetryTestFactory.managerAuth(UUID.randomUUID());
            UUID assignmentId = UUID.randomUUID();
            UUID studentId = STUDENT_A;

            TrackerAssignment assignment = TelemetryTestFactory.selectedStudentAssignment(
                    PLAN_A, studentId, true, "reason");

            when(assignmentRepository.findById(assignmentId)).thenReturn(Optional.of(assignment));

            // SELECTED_STUDENT must not be accessible via vehicle location endpoint
            assertThat(scopeService.canViewVehicleLocation(manager, PLAN_A, assignmentId)).isFalse();
        }

        @Test
        @DisplayName("visibleAssignmentIds returns empty set when user has no plan access")
        void noAccessReturnsEmptyAssignmentSet() {
            Authentication guide = TelemetryTestFactory.authWithRole("TOUR_GUIDE");

            when(accessRepository.visibleAssignments(any(), eq(PLAN_A))).thenReturn(Set.of());

            assertThat(scopeService.visibleAssignmentIds(guide, PLAN_A)).isEmpty();
        }

        @Test
        @DisplayName("canViewAssignmentTrail with null planId or null assignmentId returns false")
        void trailWithNullParamsDenied() {
            Authentication manager = TelemetryTestFactory.managerAuth(UUID.randomUUID());

            assertThat(scopeService.canViewAssignmentTrail(manager, null, UUID.randomUUID(), true)).isFalse();
            assertThat(scopeService.canViewAssignmentTrail(manager, PLAN_A, null, true)).isFalse();
        }
    }
}
