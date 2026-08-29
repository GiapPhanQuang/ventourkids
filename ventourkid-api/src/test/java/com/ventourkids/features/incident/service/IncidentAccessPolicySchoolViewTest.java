package com.ventourkids.features.incident.service;

import com.ventourkids.features.identity.repository.ParentProfileRepository;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.features.identity.service.SchoolTourAccessService;
import com.ventourkids.features.incident.entity.IncidentReport;
import com.ventourkids.features.incident.service.IncidentTourContextResolver.TourContext;
import com.ventourkids.features.parent.repository.ParentTripLinkRepository;
import com.ventourkids.features.parent.repository.TripFieldGrantRepository;
import com.ventourkids.features.roster.repository.BookingRosterAccompanyingRepository;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/**
 * Raw-SQL-to-repository migration (Phase 1): the constructor now takes JPA repositories instead of
 * a bare {@code JdbcTemplate} (see {@link IncidentAccessPolicyServiceTest} for the repository
 * wiring). This file only covers the school-representative view path via
 * {@link SchoolTourAccessService}, which remains its own collaborator either way.
 */
@ExtendWith(MockitoExtension.class)
class IncidentAccessPolicySchoolViewTest {

    @Mock private OperationPlanRepository operationPlanRepository;
    @Mock private ParentProfileRepository parentProfileRepository;
    @Mock private ParentTripLinkRepository parentTripLinkRepository;
    @Mock private TripFieldGrantRepository tripFieldGrantRepository;
    @Mock private TourGuideProfileRepository tourGuideProfileRepository;
    @Mock private OperationVehicleRepository operationVehicleRepository;
    @Mock private BookingRosterAccompanyingRepository accompanyingRepository;
    @Mock private SchoolTourAccessService schoolTourAccessService;

    private IncidentAccessPolicyService policy;

    @BeforeEach
    void setUp() {
        policy = new IncidentAccessPolicyService(
                operationPlanRepository, parentProfileRepository, parentTripLinkRepository,
                tripFieldGrantRepository, tourGuideProfileRepository, operationVehicleRepository,
                accompanyingRepository, schoolTourAccessService);
        SecurityContextHolder.clearContext();
    }

    @Test
    void schoolRepCanViewOwnSchoolTour() {
        UUID actorId = UUID.randomUUID();
        UUID planId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(actorId.toString(), "n/a",
                        List.of(new SimpleGrantedAuthority("INCIDENT_VIEW"))));
        when(schoolTourAccessService.canAccessIncidentTourAsSchoolRep(actorId, planId, bookingId))
                .thenReturn(true);

        assertThatCode(() -> policy.assertCanViewTour(actorId, new TourContext(bookingId, planId, true)))
                .doesNotThrowAnyException();
    }

    @Test
    void schoolRepCannotViewOtherSchoolTour() {
        UUID actorId = UUID.randomUUID();
        UUID planId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(actorId.toString(), "n/a",
                        List.of(new SimpleGrantedAuthority("INCIDENT_VIEW"))));
        when(schoolTourAccessService.canAccessIncidentTourAsSchoolRep(actorId, planId, bookingId))
                .thenReturn(false);

        assertThatThrownBy(() -> policy.assertCanViewTour(actorId, new TourContext(bookingId, planId, true)))
                .hasMessageContaining("not allowed");
    }

    @Test
    void schoolRepCanViewIncidentOnOwnTour() {
        UUID actorId = UUID.randomUUID();
        UUID planId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();
        IncidentReport report = new IncidentReport();
        report.setId(UUID.randomUUID());
        report.setTourId(bookingId);
        report.setTourInstanceId(planId);
        report.setReporterId(UUID.randomUUID());
        when(schoolTourAccessService.canAccessIncidentTourAsSchoolRep(actorId, planId, bookingId))
                .thenReturn(true);

        assertThatCode(() -> policy.assertCanViewIncident(actorId, report)).doesNotThrowAnyException();
    }
}
