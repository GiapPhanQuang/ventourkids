package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.incident.event.IncidentResolvedEvent;
import com.ventourkids.features.tracking.entity.IncidentReport;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import com.ventourkids.features.tracking.repository.TrackingIncidentReportRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TrackingIncidentServiceResolveAlignTest {

    private static final UUID INCIDENT_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID ACTOR_ID = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final UUID TOUR_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final String NOTE = "Da xu ly tai hien truong, hoc sinh on dinh.";

    @Mock
    private TrackingIncidentReportRepository incidentReportRepository;
    @Mock
    private TrackerAssignmentRepository trackerAssignmentRepository;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private TrackingIncidentService service;

    @BeforeEach
    void setUp() {
        service = new TrackingIncidentService(
                incidentReportRepository,
                trackerAssignmentRepository,
                new ObjectMapper(),
                eventPublisher);
    }

    @Test
    void resolveIncident_requiresNoteAndPublishesEvent() {
        IncidentReport incident = IncidentReport.builder()
                .id(INCIDENT_ID)
                .tourId(TOUR_ID)
                .status("OPEN")
                .title("Delay")
                .build();
        when(incidentReportRepository.findById(INCIDENT_ID)).thenReturn(Optional.of(incident));
        when(incidentReportRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        IncidentReport saved = service.resolveIncident(INCIDENT_ID, NOTE, ACTOR_ID);

        assertThat(saved.getStatus()).isEqualTo("RESOLVED");
        assertThat(saved.getResolutionNote()).isEqualTo(NOTE);
        ArgumentCaptor<IncidentResolvedEvent> captor = ArgumentCaptor.forClass(IncidentResolvedEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertThat(captor.getValue().incidentId()).isEqualTo(INCIDENT_ID);
    }

    @Test
    void resolveIncident_rejectsClosed() {
        IncidentReport incident = IncidentReport.builder()
                .id(INCIDENT_ID)
                .tourId(TOUR_ID)
                .status("CLOSED")
                .title("Delay")
                .build();
        when(incidentReportRepository.findById(INCIDENT_ID)).thenReturn(Optional.of(incident));

        AppException ex = assertThrows(AppException.class,
                () -> service.resolveIncident(INCIDENT_ID, NOTE, ACTOR_ID));

        assertThat(ex.getCode()).isEqualTo("INC_ALREADY_CLOSED");
        assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        verify(incidentReportRepository, never()).save(any());
    }

    @Test
    void resolveIncident_rejectsBlankNote() {
        AppException ex = assertThrows(AppException.class,
                () -> service.resolveIncident(INCIDENT_ID, "   ", ACTOR_ID));

        assertThat(ex.getCode()).isEqualTo("INC_NOTE_REQUIRED");
        verify(incidentReportRepository, never()).findById(any());
    }
}
