package com.ventourkids.features.incident.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.entity.ParentProfile;
import com.ventourkids.features.identity.entity.TourGuideProfile;
import com.ventourkids.features.identity.repository.ParentProfileRepository;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.features.identity.service.SchoolTourAccessService;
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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * Raw-SQL-to-repository migration (Phase 1): this used to be pure JdbcTemplate against
 * parent_links/trip_field_grants/operation_vehicles. Tests cover the repository wiring and the one
 * deliberately-preserved behavioral asymmetry in {@link IncidentAccessPolicyService#isTourParticipant}.
 */
@ExtendWith(MockitoExtension.class)
class IncidentAccessPolicyServiceTest {

    @Mock private OperationPlanRepository operationPlanRepository;
    @Mock private ParentProfileRepository parentProfileRepository;
    @Mock private ParentTripLinkRepository parentTripLinkRepository;
    @Mock private TripFieldGrantRepository tripFieldGrantRepository;
    @Mock private TourGuideProfileRepository tourGuideProfileRepository;
    @Mock private OperationVehicleRepository operationVehicleRepository;
    @Mock private BookingRosterAccompanyingRepository accompanyingRepository;
    @Mock private SchoolTourAccessService schoolTourAccessService;

    private IncidentAccessPolicyService service;

    @BeforeEach
    void setUp() {
        service = new IncidentAccessPolicyService(
                operationPlanRepository, parentProfileRepository, parentTripLinkRepository,
                tripFieldGrantRepository, tourGuideProfileRepository, operationVehicleRepository,
                accompanyingRepository, schoolTourAccessService);
        lenient().when(parentProfileRepository.findByAccount_Id(any())).thenReturn(Optional.empty());
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    // --- assertParentLinkedToStudent ---

    @Test
    void assertParentLinkedToStudent_linked_passes() {
        UUID parentId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        when(parentTripLinkRepository.existsActiveForStudent(studentId, null, parentId, null)).thenReturn(true);

        service.assertParentLinkedToStudent(parentId, studentId, null);
        // no exception
    }

    @Test
    void assertParentLinkedToStudent_notLinked_throwsForbidden() {
        UUID parentId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        when(parentTripLinkRepository.existsActiveForStudent(studentId, null, parentId, null)).thenReturn(false);

        assertThatThrownBy(() -> service.assertParentLinkedToStudent(parentId, studentId, null))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("not linked");
    }

    @Test
    void assertParentLinkedToStudent_staffBypass_skipsLinkCheck() {
        signInAs("ROLE_TOUR_MANAGER");
        UUID parentId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();

        service.assertParentLinkedToStudent(parentId, studentId, null);

        org.mockito.Mockito.verifyNoInteractions(parentTripLinkRepository);
    }

    // --- isTourParticipant / assertCanReportOnTour ---

    @Test
    void isTourParticipant_fieldAdultGrant_true() {
        UUID actorId = UUID.randomUUID();
        UUID planId = UUID.randomUUID();
        when(tripFieldGrantRepository.hasActiveCapability(eq(actorId), eq(planId), eq("INCIDENT_REPORT"), any()))
                .thenReturn(true);

        boolean result = service.isTourParticipant(actorId, new TourContext(null, planId, true));

        assertThat(result).isTrue();
    }

    @Test
    void isTourParticipant_accompanyingTeacherOnPlan_true() {
        UUID actorId = UUID.randomUUID();
        UUID planId = UUID.randomUUID();
        when(tripFieldGrantRepository.hasActiveCapability(eq(actorId), eq(planId), eq("INCIDENT_REPORT"), any()))
                .thenReturn(false);
        when(tourGuideProfileRepository.findByAccount_Id(actorId)).thenReturn(Optional.empty());
        when(accompanyingRepository.existsByOperationPlan_IdAndAccountIdAndRosterStatusAndParticipantRoleIn(
                eq(planId),
                eq(actorId),
                eq(AccompanyingRosterStatus.ACTIVE),
                eq(java.util.Set.of(
                        AccompanyingParticipantRole.TEACHER,
                        AccompanyingParticipantRole.HOMEROOM_TEACHER))))
                .thenReturn(true);

        boolean result = service.isTourParticipant(actorId, new TourContext(UUID.randomUUID(), planId, true));

        assertThat(result).isTrue();
    }

    @Test
    void assertCanReportOnTour_accompanyingTeacher_passes() {
        UUID actorId = UUID.randomUUID();
        UUID planId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();
        when(tripFieldGrantRepository.hasActiveCapability(eq(actorId), eq(planId), eq("INCIDENT_REPORT"), any()))
                .thenReturn(false);
        when(tourGuideProfileRepository.findByAccount_Id(actorId)).thenReturn(Optional.empty());
        when(accompanyingRepository.existsByOperationPlan_IdAndAccountIdAndRosterStatusAndParticipantRoleIn(
                eq(planId),
                eq(actorId),
                eq(AccompanyingRosterStatus.ACTIVE),
                any()))
                .thenReturn(true);

        service.assertCanReportOnTour(actorId, new TourContext(bookingId, planId, true));
    }

    @Test
    void isTourParticipant_assignedActiveGuideOnPlan_true() {
        UUID actorId = UUID.randomUUID();
        UUID planId = UUID.randomUUID();
        UUID guideProfileId = UUID.randomUUID();
        TourGuideProfile profile = mockGuideProfile(guideProfileId, TourGuideStatus.ACTIVE);
        when(tourGuideProfileRepository.findByAccount_Id(actorId)).thenReturn(Optional.of(profile));
        when(operationVehicleRepository.existsByOperationPlanIdAndTourGuideProfileId(planId, guideProfileId))
                .thenReturn(true);

        boolean result = service.isTourParticipant(actorId, new TourContext(null, planId, true));

        assertThat(result).isTrue();
    }

    @Test
    void isTourParticipant_inactiveGuideOnPlan_falseViaOperationPlanBranch() {
        UUID actorId = UUID.randomUUID();
        UUID planId = UUID.randomUUID();
        TourGuideProfile profile = mockGuideProfile(UUID.randomUUID(), TourGuideStatus.INACTIVE);
        when(tourGuideProfileRepository.findByAccount_Id(actorId)).thenReturn(Optional.of(profile));

        boolean result = service.isTourParticipant(actorId, new TourContext(null, planId, true));

        assertThat(result).isFalse();
        org.mockito.Mockito.verify(operationVehicleRepository, org.mockito.Mockito.never())
                .existsByOperationPlanIdAndTourGuideProfileId(any(), any());
    }

    /**
     * Preserved asymmetry from the original raw SQL: the booking-id fallback branch's inline guide
     * check does NOT filter by guide status, unlike the operation-plan branch (isAssignedGuideOnPlan).
     * An INACTIVE guide is rejected via operationPlanId but accepted via the bookingId fallback.
     */
    @Test
    void isTourParticipant_inactiveGuide_bookingIdFallback_stillTrue_preservedAsymmetry() {
        UUID actorId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();
        UUID planId = UUID.randomUUID();
        UUID guideProfileId = UUID.randomUUID();
        OperationPlan plan = new OperationPlan();
        plan.setId(planId);
        when(operationPlanRepository.findByBookingId(bookingId)).thenReturn(Optional.of(plan));
        when(tripFieldGrantRepository.hasActiveCapability(eq(actorId), eq(planId), eq("INCIDENT_REPORT"), any()))
                .thenReturn(false);
        when(parentTripLinkRepository.existsActiveForOperationPlan(planId, actorId, null)).thenReturn(false);
        TourGuideProfile inactiveProfile = mockGuideProfile(guideProfileId, TourGuideStatus.INACTIVE);
        when(tourGuideProfileRepository.findByAccount_Id(actorId)).thenReturn(Optional.of(inactiveProfile));
        when(operationVehicleRepository.existsByOperationPlanIdAndTourGuideProfileId(planId, guideProfileId))
                .thenReturn(true);

        boolean result = service.isTourParticipant(actorId, new TourContext(bookingId, null, false));

        assertThat(result).isTrue();
    }

    @Test
    void isTourParticipant_bookingIdFallback_parentLink_true() {
        UUID actorId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();
        UUID planId = UUID.randomUUID();
        OperationPlan plan = new OperationPlan();
        plan.setId(planId);
        when(operationPlanRepository.findByBookingId(bookingId)).thenReturn(Optional.of(plan));
        when(tripFieldGrantRepository.hasActiveCapability(eq(actorId), eq(planId), eq("INCIDENT_REPORT"), any()))
                .thenReturn(false);
        when(parentTripLinkRepository.existsActiveForOperationPlan(planId, actorId, null)).thenReturn(true);

        boolean result = service.isTourParticipant(actorId, new TourContext(bookingId, null, false));

        assertThat(result).isTrue();
    }

    @Test
    void isTourParticipant_noBookingNoPlan_false() {
        UUID actorId = UUID.randomUUID();
        boolean result = service.isTourParticipant(actorId, new TourContext(null, null, false));
        assertThat(result).isFalse();
    }

    // --- assertCanCreateReportOnTour (plan COMPLETED gate) ---

    @Test
    void assertCanCreateReportOnTour_planCompleted_throwsEvenIfParticipant() {
        UUID actorId = UUID.randomUUID();
        UUID planId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();
        when(tripFieldGrantRepository.hasActiveCapability(eq(actorId), eq(planId), eq("INCIDENT_REPORT"), any()))
                .thenReturn(true);
        OperationPlan plan = new OperationPlan();
        plan.setId(planId);
        plan.setStatus(OperationPlanStatus.COMPLETED);
        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan));

        assertThatThrownBy(() -> service.assertCanCreateReportOnTour(actorId, new TourContext(bookingId, planId, true)))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("completed");
    }

    // --- assertCanViewIncident (parent-only viewer + affected-student scoping) ---

    @Test
    void assertCanViewIncident_parentOnlyViewer_notLinkedToAffectedStudent_throws() {
        signInAs("INCIDENT_VIEW_CHILD");
        UUID actorId = UUID.randomUUID();
        UUID planId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();
        IncidentReport report = incidentReport(bookingId, planId, UUID.randomUUID(), "[\"" + UUID.randomUUID() + "\"]");
        when(tripFieldGrantRepository.hasActiveCapability(eq(actorId), eq(planId), eq("INCIDENT_REPORT"), any()))
                .thenReturn(true);
        when(parentTripLinkRepository.existsActiveForAnyAffectedStudent(
                eq(actorId), eq(null), eq(planId), eq(bookingId), any())).thenReturn(false);

        assertThatThrownBy(() -> service.assertCanViewIncident(actorId, report))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("linked child");
    }

    @Test
    void assertCanViewIncident_reporterAlwaysAllowed() {
        UUID actorId = UUID.randomUUID();
        IncidentReport report = incidentReport(UUID.randomUUID(), UUID.randomUUID(), actorId, null);

        service.assertCanViewIncident(actorId, report);
        // no exception, no repository interaction needed for tour-participant check
    }

    // --- isVisibleOnParentTourList ---

    @Test
    void isParentRestrictedViewer_roleParentEvenWithIncidentView() {
        signInAs("ROLE_PARENT", "INCIDENT_VIEW", "INCIDENT_VIEW_CHILD");

        assertThat(service.isParentRestrictedViewer()).isTrue();
    }

    @Test
    void isVisibleOnParentTourList_emptyAffected_true() {
        UUID parentId = UUID.randomUUID();
        IncidentReport report = incidentReport(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "[]");

        assertThat(service.isVisibleOnParentTourList(parentId, report)).isTrue();
    }

    @Test
    void isVisibleOnParentTourList_nullAffected_true() {
        UUID parentId = UUID.randomUUID();
        IncidentReport report = incidentReport(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), null);

        assertThat(service.isVisibleOnParentTourList(parentId, report)).isTrue();
    }

    @Test
    void isVisibleOnParentTourList_linkedToAffected_true() {
        UUID parentId = UUID.randomUUID();
        UUID planId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();
        UUID childId = UUID.randomUUID();
        String affectedJson = "[\"" + childId + "\"]";
        IncidentReport report = incidentReport(bookingId, planId, UUID.randomUUID(), affectedJson);
        when(parentTripLinkRepository.existsActiveForAnyAffectedStudent(
                eq(parentId), eq(null), eq(planId), eq(bookingId), eq(affectedJson))).thenReturn(true);

        assertThat(service.isVisibleOnParentTourList(parentId, report)).isTrue();
    }

    @Test
    void isVisibleOnParentTourList_notLinkedToAffected_false() {
        UUID parentId = UUID.randomUUID();
        UUID planId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();
        String affectedJson = "[\"" + UUID.randomUUID() + "\"]";
        IncidentReport report = incidentReport(bookingId, planId, UUID.randomUUID(), affectedJson);
        when(parentTripLinkRepository.existsActiveForAnyAffectedStudent(
                eq(parentId), eq(null), eq(planId), eq(bookingId), eq(affectedJson))).thenReturn(false);

        assertThat(service.isVisibleOnParentTourList(parentId, report)).isFalse();
    }

    private IncidentReport incidentReport(UUID bookingId, UUID planId, UUID reporterId, String affectedStudentIdsJson) {
        IncidentReport report = new IncidentReport();
        report.setTourId(bookingId);
        report.setTourInstanceId(planId);
        report.setReporterId(reporterId);
        report.setStatus(IncidentStatus.OPEN);
        report.setAffectedStudentIds(affectedStudentIdsJson);
        return report;
    }

    private TourGuideProfile mockGuideProfile(UUID id, TourGuideStatus status) {
        TourGuideProfile profile = new TourGuideProfile();
        profile.setId(id);
        profile.setStatus(status);
        return profile;
    }

    private void signInAs(String... authorities) {
        List<GrantedAuthority> granted = java.util.Arrays.stream(authorities)
                .<GrantedAuthority>map(SimpleGrantedAuthority::new)
                .toList();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("user", "pw", granted));
    }
}
