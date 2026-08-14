package com.ventourkids.features.incident.service;

import com.ventourkids.features.identity.service.SchoolTourAccessService;
import com.ventourkids.features.incident.entity.IncidentReport;
import com.ventourkids.features.incident.service.IncidentTourContextResolver.TourContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IncidentAccessPolicySchoolViewTest {

    @Mock
    private JdbcTemplate jdbcTemplate;

    @Mock
    private SchoolTourAccessService schoolTourAccessService;

    private IncidentAccessPolicyService policy;

    @BeforeEach
    void setUp() {
        policy = new IncidentAccessPolicyService(jdbcTemplate, schoolTourAccessService);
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
