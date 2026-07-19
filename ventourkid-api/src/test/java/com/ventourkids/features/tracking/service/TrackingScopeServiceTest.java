package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.entity.AssignmentTargetType;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import com.ventourkids.features.tracking.repository.TrackingOperationAccessRepository;
import com.ventourkids.features.tracking.testutil.TelemetryTestFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TrackingScopeServiceTest {
    private TrackerAssignmentRepository trackerAssignmentRepository;
    private TrackingOperationAccessRepository operationAccessRepository;
    private TrackingScopeService trackingScopeService;

    @BeforeEach
    void setUp() {
        trackerAssignmentRepository = mock(TrackerAssignmentRepository.class);
        operationAccessRepository = mock(TrackingOperationAccessRepository.class);
        trackingScopeService = new TrackingScopeService(trackerAssignmentRepository, operationAccessRepository);
    }

    @Test
    void canViewOperationPlanLocations_allowsInternalRoles() {
        UUID operationPlanId = UUID.randomUUID();
        Authentication auth = TelemetryTestFactory.authWithRole("TOUR_MANAGER");
        when(operationAccessRepository.hasOperationAccess(any(TrackingPrincipal.class), eq(operationPlanId)))
                .thenReturn(true);

        assertThat(trackingScopeService.canViewOperationPlanLocations(auth, operationPlanId)).isTrue();
    }

    @Test
    void canViewOperationPlanLocations_allowsParentSummaryEndpoint() {
        UUID operationPlanId = UUID.randomUUID();
        Authentication auth = TelemetryTestFactory.parentAuth(UUID.randomUUID());
        when(operationAccessRepository.hasOperationAccess(any(TrackingPrincipal.class), eq(operationPlanId)))
                .thenReturn(true);

        assertThat(trackingScopeService.canViewOperationPlanLocations(auth, operationPlanId)).isTrue();
    }

    @Test
    void canViewOperationPlanLocations_deniesSalesStaff() {
        Authentication auth = TelemetryTestFactory.authWithRole("SALES_STAFF");
        assertThat(trackingScopeService.canViewOperationPlanLocations(auth, UUID.randomUUID())).isFalse();
    }

    @Test
    void canViewSelectedStudentLatest_requiresSchoolConfirmation() {
        UUID studentId = UUID.randomUUID();
        UUID planId = UUID.randomUUID();
        TrackerAssignment assignment = TelemetryTestFactory.selectedStudentAssignment(planId, studentId, false, "Medical need");
        when(trackerAssignmentRepository.findByTargetTypeAndTargetIdAndOperationPlanIdAndActiveTrue(
                eq(AssignmentTargetType.SELECTED_STUDENT), eq(studentId), eq(planId)))
                .thenReturn(Optional.of(assignment));

        Authentication auth = TelemetryTestFactory.authWithRole("TOUR_GUIDE");
        assertThat(trackingScopeService.canViewSelectedStudentLatest(auth, planId, studentId)).isFalse();
    }

    @Test
    void canViewSelectedStudentLatest_requiresReason() {
        UUID studentId = UUID.randomUUID();
        UUID planId = UUID.randomUUID();
        TrackerAssignment assignment = TelemetryTestFactory.selectedStudentAssignment(planId, studentId, true, null);
        when(trackerAssignmentRepository.findByTargetTypeAndTargetIdAndOperationPlanIdAndActiveTrue(
                eq(AssignmentTargetType.SELECTED_STUDENT), eq(studentId), eq(planId)))
                .thenReturn(Optional.of(assignment));

        Authentication auth = TelemetryTestFactory.authWithRole("TOUR_GUIDE");
        assertThat(trackingScopeService.canViewSelectedStudentLatest(auth, planId, studentId)).isFalse();
    }

    @Test
    void canViewSelectedStudentTrail_deniesParentByDefault() {
        UUID studentId = UUID.randomUUID();
        UUID planId = UUID.randomUUID();
        TrackerAssignment assignment = TelemetryTestFactory.selectedStudentAssignment(planId, studentId, true, "Medical need");
        when(trackerAssignmentRepository.findByTargetTypeAndTargetIdAndOperationPlanIdAndActiveTrue(
                eq(AssignmentTargetType.SELECTED_STUDENT), eq(studentId), eq(planId)))
                .thenReturn(Optional.of(assignment));

        Authentication auth = TelemetryTestFactory.parentAuth(UUID.randomUUID());
        assertThat(trackingScopeService.canViewSelectedStudentTrail(auth, planId, studentId, true)).isFalse();
    }

    @Test
    void canViewSelectedStudentLatest_deniesParentPreciseGps() {
        UUID studentId = UUID.randomUUID();
        UUID planId = UUID.randomUUID();
        TrackerAssignment assignment = TelemetryTestFactory.selectedStudentAssignment(planId, studentId, true, "Medical need");
        when(trackerAssignmentRepository.findByTargetTypeAndTargetIdAndOperationPlanIdAndActiveTrue(
                eq(AssignmentTargetType.SELECTED_STUDENT), eq(studentId), eq(planId)))
                .thenReturn(Optional.of(assignment));

        Authentication auth = TelemetryTestFactory.parentAuth(UUID.randomUUID());
        assertThat(trackingScopeService.canViewSelectedStudentLatest(auth, planId, studentId)).isFalse();
    }

    @Test
    void canViewRawTelemetry_allowsAssignedManagerOnlyWithReason() {
        UUID operationPlanId = UUID.randomUUID();
        Authentication admin = TelemetryTestFactory.authWithRole("ADMIN");
        Authentication manager = TelemetryTestFactory.authWithRole("TOUR_MANAGER");
        Authentication guide = TelemetryTestFactory.authWithRole("TOUR_GUIDE");
        when(operationAccessRepository.hasOperationAccess(any(TrackingPrincipal.class), eq(operationPlanId)))
                .thenReturn(true);

        assertThat(trackingScopeService.canViewRawTelemetry(manager, operationPlanId, true)).isTrue();
        assertThat(trackingScopeService.canViewRawTelemetry(manager, operationPlanId, false)).isFalse();
        assertThat(trackingScopeService.canViewRawTelemetry(admin, operationPlanId, true)).isFalse();
        assertThat(trackingScopeService.canViewRawTelemetry(guide, operationPlanId, true)).isFalse();
    }
}
