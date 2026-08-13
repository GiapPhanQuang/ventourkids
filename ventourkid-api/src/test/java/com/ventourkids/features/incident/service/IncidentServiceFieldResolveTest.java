package com.ventourkids.features.incident.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.incident.entity.IncidentReport;
import com.ventourkids.features.incident.entity.IncidentSeverity;
import com.ventourkids.features.incident.entity.IncidentStatus;
import com.ventourkids.features.incident.entity.IncidentType;
import com.ventourkids.features.incident.entity.ReporterRole;
import com.ventourkids.features.incident.event.IncidentResolvedEvent;
import com.ventourkids.features.incident.repository.IncidentReportRepository;
import com.ventourkids.features.media.service.MediaStorageService;
import com.ventourkids.features.roster.service.RosterStudentNameResolver;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IncidentServiceFieldResolveTest {

    private static final UUID ACTOR_ID = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final UUID INCIDENT_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID TOUR_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final String NOTE = "Da dua hoc sinh nghi tai khu cho, theo doi 15 phut.";

    @Mock
    private IncidentReportRepository incidentRepository;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private IncidentTourContextResolver tourContextResolver;
    @Mock
    private IncidentDisplayContextService displayContextService;
    @Mock
    private MediaStorageService mediaStorageService;
    @Mock
    private TrackerAssignmentRepository trackerAssignmentRepository;
    @Mock
    private IncidentAccessPolicyService accessPolicy;
    @Mock
    private MissingStudentContextResolver missingStudentContextResolver;
    @Mock
    private RosterStudentNameResolver rosterStudentNameResolver;

    private IncidentServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new IncidentServiceImpl(
                incidentRepository,
                eventPublisher,
                new ObjectMapper(),
                tourContextResolver,
                displayContextService,
                mediaStorageService,
                trackerAssignmentRepository,
                accessPolicy,
                missingStudentContextResolver,
                rosterStudentNameResolver);
    }

    @Test
    void resolveFieldIncident_allowsOpenCriticalWithoutAcknowledge() {
        IncidentReport report = openReport(IncidentSeverity.CRITICAL, IncidentType.MEDICAL);
        when(incidentRepository.findById(INCIDENT_ID)).thenReturn(Optional.of(report));
        when(incidentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        stubDisplay();

        var response = service.resolveFieldIncident(INCIDENT_ID, NOTE, ACTOR_ID);

        assertThat(response.status()).isEqualTo(IncidentStatus.RESOLVED);
        assertThat(response.resolvedBy()).isEqualTo(ACTOR_ID);
        assertThat(response.resolutionNote()).isEqualTo(NOTE);
        ArgumentCaptor<IncidentResolvedEvent> captor = ArgumentCaptor.forClass(IncidentResolvedEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertThat(captor.getValue().resolvedBy()).isEqualTo(ACTOR_ID);
        verify(accessPolicy).assertCanFieldResolve(ACTOR_ID, report);
    }

    @Test
    void resolveFieldIncident_rejectsClosed() {
        IncidentReport report = openReport(IncidentSeverity.LOW, IncidentType.DELAY);
        report.setStatus(IncidentStatus.CLOSED);
        when(incidentRepository.findById(INCIDENT_ID)).thenReturn(Optional.of(report));

        AppException ex = assertThrows(AppException.class,
                () -> service.resolveFieldIncident(INCIDENT_ID, NOTE, ACTOR_ID));

        assertThat(ex.getCode()).isEqualTo("INC_ALREADY_CLOSED");
        assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        verify(incidentRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void archiveIncidentsForCompletedPlan_closesRemainingIncidents() {
        IncidentReport resolved = openReport(IncidentSeverity.MEDIUM, IncidentType.DELAY);
        resolved.setStatus(IncidentStatus.RESOLVED);
        IncidentReport alreadyClosed = openReport(IncidentSeverity.LOW, IncidentType.OTHER);
        alreadyClosed.setId(UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb"));
        alreadyClosed.setStatus(IncidentStatus.CLOSED);
        UUID bookingId = UUID.fromString("eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee");

        when(incidentRepository.findByTourInstanceIdOrderByCreatedAtDesc(TOUR_ID))
                .thenReturn(List.of(resolved, alreadyClosed));
        when(incidentRepository.findByTourIdOrderByCreatedAtDesc(TOUR_ID)).thenReturn(List.of());
        when(incidentRepository.findByTourIdOrderByCreatedAtDesc(bookingId)).thenReturn(List.of());

        service.archiveIncidentsForCompletedPlan(TOUR_ID, bookingId);

        assertThat(resolved.getStatus()).isEqualTo(IncidentStatus.CLOSED);
        assertThat(alreadyClosed.getStatus()).isEqualTo(IncidentStatus.CLOSED);
        verify(incidentRepository).save(resolved);
        verify(incidentRepository, never()).save(alreadyClosed);
    }

    private void stubDisplay() {
        when(displayContextService.resolveTour(any(), any()))
                .thenReturn(new IncidentDisplayContextService.TourDisplay("Tour test", "Truong test"));
        when(displayContextService.resolveReporterName(any())).thenReturn("Guide");
    }

    private IncidentReport openReport(IncidentSeverity severity, IncidentType type) {
        IncidentReport report = new IncidentReport();
        report.setId(INCIDENT_ID);
        report.setTourId(TOUR_ID);
        report.setTourInstanceId(TOUR_ID);
        report.setReporterId(ACTOR_ID);
        report.setReporterRole(ReporterRole.TOUR_GUIDE);
        report.setIncidentType(type);
        report.setSeverity(severity);
        report.setStatus(IncidentStatus.OPEN);
        report.setTitle("Su co");
        report.setIncidentTime(Instant.parse("2026-08-12T01:00:00Z"));
        return report;
    }
}
