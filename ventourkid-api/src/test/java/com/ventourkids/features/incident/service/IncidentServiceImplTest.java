package com.ventourkids.features.incident.service;



import com.fasterxml.jackson.databind.ObjectMapper;

import com.ventourkids.features.incident.dto.AttachEvidenceRequest;

import com.ventourkids.features.incident.dto.CreateIncidentRequest;

import com.ventourkids.features.incident.dto.MissingStudentRequest;

import com.ventourkids.features.incident.entity.EvidenceType;

import com.ventourkids.features.incident.entity.IncidentSeverity;

import com.ventourkids.features.incident.entity.IncidentStatus;

import com.ventourkids.features.incident.entity.IncidentType;

import com.ventourkids.features.incident.entity.ReporterRole;

import com.ventourkids.features.incident.event.IncidentCreatedEvent;

import com.ventourkids.features.incident.event.MissingStudentEscalatedEvent;

import com.ventourkids.features.incident.repository.IncidentReportRepository;

import com.ventourkids.features.media.service.MediaStorageService;
import com.ventourkids.features.roster.service.RosterStudentNameResolver;

import org.junit.jupiter.api.BeforeEach;

import org.junit.jupiter.api.Test;

import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.ArgumentCaptor;

import org.mockito.Mock;

import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.context.ApplicationEventPublisher;



import java.time.Instant;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import java.util.UUID;



import static org.assertj.core.api.Assertions.assertThat;

import static org.mockito.ArgumentMatchers.any;

import static org.mockito.Mockito.verify;

import static org.mockito.Mockito.when;
import static org.mockito.Mockito.lenient;



@ExtendWith(MockitoExtension.class)

class IncidentServiceImplTest {



    private static final UUID ACTOR_ID = UUID.fromString("00000000-0000-0000-0000-0000000000a1");

    private static final UUID TOUR_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    private static final UUID STUDENT_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");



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

    private IncidentAccessPolicyService accessPolicy;

    @Mock
    private MissingStudentContextResolver missingStudentContextResolver;

    @Mock
    private RosterStudentNameResolver rosterStudentNameResolver;

    @Mock
    private MissingStudentPhoneTreeResolver missingStudentPhoneTreeResolver;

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

                accessPolicy,
                missingStudentContextResolver,
                rosterStudentNameResolver,
                missingStudentPhoneTreeResolver);

        lenient().when(missingStudentContextResolver.resolve(any(), any())).thenReturn(
                Map.of("lastAttendance", Map.of("status", "NOT_AVAILABLE"),
                        "studentTrackerLocation", Map.of("status", "NOT_AVAILABLE")));
        lenient().when(missingStudentPhoneTreeResolver.resolve(any())).thenReturn(Map.of("reminder", "call"));

    }



    @Test

    void createIncident_publishesCreatedEventWithOpenStatus() {

        CreateIncidentRequest request = new CreateIncidentRequest();

        request.setTourId(TOUR_ID);

        request.setReporterRole(ReporterRole.TOUR_GUIDE);

        request.setIncidentType(IncidentType.MEDICAL);

        request.setSeverity(IncidentSeverity.MEDIUM);

        request.setTitle("Hoc sinh bi nga");

        request.setIncidentTime(Instant.parse("2026-07-16T09:30:00Z"));



        when(tourContextResolver.resolve(TOUR_ID, null))

                .thenReturn(new IncidentTourContextResolver.TourContext(TOUR_ID, null, true));

        when(displayContextService.resolveTour(TOUR_ID, null))

                .thenReturn(new IncidentDisplayContextService.TourDisplay("Tour test", "Truong test"));

        when(displayContextService.resolveReporterName(ACTOR_ID)).thenReturn("Dao Hoang");

        when(incidentRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));



        var response = service.createIncident(request, ACTOR_ID);



        assertThat(response.status()).isEqualTo(IncidentStatus.OPEN);

        assertThat(response.severity()).isEqualTo(IncidentSeverity.MEDIUM);



        ArgumentCaptor<IncidentCreatedEvent> eventCaptor =

                ArgumentCaptor.forClass(IncidentCreatedEvent.class);

        verify(eventPublisher).publishEvent(eventCaptor.capture());

        assertThat(eventCaptor.getValue().reporterId()).isEqualTo(ACTOR_ID);

    }



    @Test

    void createIncident_rejectsLostStudentType() {

        CreateIncidentRequest request = new CreateIncidentRequest();

        request.setTourId(TOUR_ID);

        request.setReporterRole(ReporterRole.TOUR_GUIDE);

        request.setIncidentType(IncidentType.LOST_STUDENT);

        request.setSeverity(IncidentSeverity.CRITICAL);

        request.setTitle("Mat hoc sinh");

        request.setIncidentTime(Instant.parse("2026-07-16T09:30:00Z"));



        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.createIncident(request, ACTOR_ID))

                .isInstanceOf(com.ventourkids.common.exception.AppException.class)

                .extracting(ex -> ((com.ventourkids.common.exception.AppException) ex).getCode())

                .isEqualTo("INC_USE_MISSING_STUDENT_FLOW");

    }



    @Test

    void createIncident_persistsEvidencesOnReportRow() {

        CreateIncidentRequest request = new CreateIncidentRequest();

        request.setTourId(TOUR_ID);

        request.setReporterRole(ReporterRole.TOUR_GUIDE);

        request.setIncidentType(IncidentType.MEDICAL);

        request.setSeverity(IncidentSeverity.MEDIUM);

        request.setTitle("Hoc sinh bi nga");

        request.setIncidentTime(Instant.parse("2026-07-16T09:30:00Z"));



        AttachEvidenceRequest evidence = new AttachEvidenceRequest();

        evidence.setEvidenceType(EvidenceType.NOTE);

        evidence.setNoteContent("Da so cuu tai cho");

        request.setEvidences(List.of(evidence));



        when(tourContextResolver.resolve(TOUR_ID, null))

                .thenReturn(new IncidentTourContextResolver.TourContext(TOUR_ID, null, true));

        when(displayContextService.resolveTour(TOUR_ID, null))

                .thenReturn(new IncidentDisplayContextService.TourDisplay("Tour test", "Truong test"));

        when(displayContextService.resolveReporterName(ACTOR_ID)).thenReturn("Dao Hoang");

        when(incidentRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));



        var response = service.createIncident(request, ACTOR_ID);



        assertThat(response.evidences()).hasSize(1);

        assertThat(response.evidences().get(0).noteContent()).isEqualTo("Da so cuu tai cho");

        assertThat(response.evidences().get(0).uploadedBy()).isEqualTo(ACTOR_ID);

    }



    @Test

    void handleMissingStudent_createsCriticalLostStudentIncident() {

        MissingStudentRequest request = new MissingStudentRequest();

        request.setTourId(TOUR_ID);

        request.setMissingStudentId(STUDENT_ID);

        request.setLastSeenDescription("Nhin thay lan cuoi tai bai bien");
        request.setWitnessName("GV Chu Nhiem");
        request.setTrackerType("NONE");



        when(tourContextResolver.resolve(TOUR_ID, null))

                .thenReturn(new IncidentTourContextResolver.TourContext(TOUR_ID, null, true));

        when(displayContextService.resolveTour(TOUR_ID, null))

                .thenReturn(new IncidentDisplayContextService.TourDisplay("Tour test", "Truong test"));

        when(displayContextService.resolveReporterName(ACTOR_ID)).thenReturn("Dao Hoang");

        when(incidentRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));



        var response = service.handleMissingStudent(request, ACTOR_ID);



        assertThat(response.incidentType()).isEqualTo(IncidentType.LOST_STUDENT);

        assertThat(response.severity()).isEqualTo(IncidentSeverity.CRITICAL);

        assertThat(response.status()).isEqualTo(IncidentStatus.OPEN);



        ArgumentCaptor<MissingStudentEscalatedEvent> eventCaptor =

                ArgumentCaptor.forClass(MissingStudentEscalatedEvent.class);

        verify(eventPublisher).publishEvent(eventCaptor.capture());

        assertThat(eventCaptor.getValue().missingStudentId()).isEqualTo(STUDENT_ID);

        assertThat(eventCaptor.getValue().trackerType()).isEqualTo("NONE");

        verify(eventPublisher, org.mockito.Mockito.never())
                .publishEvent(org.mockito.ArgumentMatchers.isA(IncidentCreatedEvent.class));

    }



    @Test

    @SuppressWarnings("unchecked")

    void handleMissingStudent_doesNotTreatGuidePhoneAsStudentTracker() throws Exception {

        MissingStudentRequest request = new MissingStudentRequest();

        request.setTourId(TOUR_ID);

        request.setMissingStudentId(STUDENT_ID);

        request.setLastSeenDescription("Khong thay hoc sinh sau khi diem danh");
        request.setWitnessName("HDV xe 1");
        request.setTrackerType("GUIDE_PHONE");

        when(missingStudentContextResolver.resolve(any(), any())).thenReturn(Map.of(
                "lastAttendance", Map.of("status", "NOT_AVAILABLE"),
                "studentTrackerLocation", Map.of(
                        "status", "NOT_AVAILABLE",
                        "locationType", "NONE",
                        "reason", "STUDENT_GPS_RETIRED")));

        when(tourContextResolver.resolve(TOUR_ID, null))

                .thenReturn(new IncidentTourContextResolver.TourContext(TOUR_ID, null, true));

        when(displayContextService.resolveTour(TOUR_ID, null))

                .thenReturn(new IncidentDisplayContextService.TourDisplay("Tour test", "Truong test"));

        when(displayContextService.resolveReporterName(ACTOR_ID)).thenReturn("Dao Hoang");

        when(incidentRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));



        service.handleMissingStudent(request, ACTOR_ID);



        ArgumentCaptor<MissingStudentEscalatedEvent> eventCaptor =

                ArgumentCaptor.forClass(MissingStudentEscalatedEvent.class);

        verify(eventPublisher).publishEvent(eventCaptor.capture());

        assertThat(eventCaptor.getValue().trackerType()).isEqualTo("NONE");

        Map<String, Object> snapshot = new ObjectMapper().readValue(

                eventCaptor.getValue().lastTrackerSnapshot(),

                Map.class);

        assertThat(snapshot).containsEntry("status", "NOT_AVAILABLE");
        assertThat(snapshot).containsEntry("locationType", "NONE");

    }

}

