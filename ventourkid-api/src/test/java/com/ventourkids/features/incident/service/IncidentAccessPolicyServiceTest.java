package com.ventourkids.features.incident.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.incident.entity.IncidentReport;
import com.ventourkids.features.incident.service.IncidentTourContextResolver.TourContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Arrays;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link IncidentAccessPolicyService} — ACL cấp đối tượng cho sự cố hiện trường.
 */
@ExtendWith(MockitoExtension.class)
class IncidentAccessPolicyServiceTest {

    @Mock
    private JdbcTemplate jdbcTemplate;

    private IncidentAccessPolicyService service;

    private final UUID actorId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new IncidentAccessPolicyService(jdbcTemplate);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void authAs(String... authorities) {
        var granted = Arrays.stream(authorities).map(SimpleGrantedAuthority::new).toList();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("actor", null, granted));
    }

    private TourContext tour() {
        return new TourContext(UUID.randomUUID(), null, false); // chỉ có bookingId
    }

    @Test
    void canViewAnyTour_trueForGlobalAuthority() {
        authAs("ROLE_ADMIN");
        assertThat(service.canViewAnyTour()).isTrue();
    }

    @Test
    void canViewAnyTour_falseForNonGlobalAuthority() {
        authAs("ROLE_PARENT");
        assertThat(service.canViewAnyTour()).isFalse();
    }

    @Test
    void assertCanReportOnTour_nullActor_unauthorized() {
        assertThat(assertThrows(AppException.class, () -> service.assertCanReportOnTour(null, tour())).getCode())
                .isEqualTo("INC_UNAUTHORIZED");
    }

    @Test
    void assertCanReportOnTour_nullTour_required() {
        assertThat(assertThrows(AppException.class, () -> service.assertCanReportOnTour(actorId, null)).getCode())
                .isEqualTo("INC_TOUR_REQUIRED");
    }

    @Test
    void assertCanReportOnTour_globalAuthority_passesWithoutDb() {
        authAs("INCIDENT_MANAGE");
        assertThatCode(() -> service.assertCanReportOnTour(actorId, tour())).doesNotThrowAnyException();
        verifyNoInteractions(jdbcTemplate);
    }

    @Test
    void assertCanViewTour_notParticipant_forbidden() {
        authAs("ROLE_PARENT");
        // tour chỉ có bookingId → chạy đúng 1 query fallback (5 tham số) → false
        when(jdbcTemplate.queryForObject(anyString(), eq(Boolean.class),
                any(), any(), any(), any(), any())).thenReturn(false);

        assertThat(assertThrows(AppException.class, () -> service.assertCanViewTour(actorId, tour())).getCode())
                .isEqualTo("INC_TOUR_FORBIDDEN");
    }

    @Test
    void assertCanViewIncident_nullReport_notFound() {
        assertThat(assertThrows(AppException.class, () -> service.assertCanViewIncident(actorId, null)).getCode())
                .isEqualTo("INC_NOT_FOUND");
    }

    @Test
    void assertCanViewIncident_reporterSelf_passesWithoutDb() {
        authAs("ROLE_PARENT"); // không phải global
        IncidentReport report = mock(IncidentReport.class);
        when(report.getReporterId()).thenReturn(actorId);

        assertThatCode(() -> service.assertCanViewIncident(actorId, report)).doesNotThrowAnyException();
        verifyNoInteractions(jdbcTemplate);
    }

    @Test
    void assertCanViewIncident_globalAuthority_passesWithoutDb() {
        authAs("INCIDENT_MANAGE");
        IncidentReport report = mock(IncidentReport.class);

        assertThatCode(() -> service.assertCanViewIncident(actorId, report)).doesNotThrowAnyException();
        verifyNoInteractions(jdbcTemplate);
    }
}
