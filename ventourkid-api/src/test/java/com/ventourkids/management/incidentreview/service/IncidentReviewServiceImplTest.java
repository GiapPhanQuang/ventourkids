package com.ventourkids.management.incidentreview.service;



import com.fasterxml.jackson.databind.ObjectMapper;

import com.ventourkids.common.exception.AppException;

import com.ventourkids.features.incident.entity.IncidentReport;

import com.ventourkids.features.incident.entity.IncidentSeverity;

import com.ventourkids.features.incident.entity.IncidentStatus;

import com.ventourkids.features.incident.entity.IncidentType;

import com.ventourkids.features.incident.entity.ReporterRole;

import com.ventourkids.features.incident.repository.IncidentReportRepository;

import com.ventourkids.features.incident.service.IncidentDisplayContextService;

import com.ventourkids.features.incident.service.IncidentTourContextResolver;

import com.ventourkids.features.media.service.MediaStorageService;

import com.ventourkids.management.incidentreview.dto.EscalateIncidentRequest;

import com.ventourkids.management.incidentreview.dto.ResolveIncidentRequest;

import org.junit.jupiter.api.BeforeEach;

import org.junit.jupiter.api.Test;

import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.Mock;

import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.context.ApplicationEventPublisher;

import org.springframework.http.HttpStatus;



import java.time.Instant;

import java.util.Optional;

import java.util.UUID;



import static org.assertj.core.api.Assertions.assertThat;

import static org.junit.jupiter.api.Assertions.assertThrows;

import static org.mockito.Mockito.mock;

import static org.mockito.Mockito.when;



@ExtendWith(MockitoExtension.class)

class IncidentReviewServiceImplTest {



    private static final UUID INCIDENT_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

    private static final UUID MANAGER_ID = UUID.fromString("00000000-0000-0000-0000-0000000000b1");



    @Mock

    private IncidentReportRepository incidentRepository;

    @Mock

    private ApplicationEventPublisher eventPublisher;



    private IncidentReviewServiceImpl service;



    @BeforeEach

    void setUp() {

        service = new IncidentReviewServiceImpl(

                incidentRepository,

                eventPublisher,

                new ObjectMapper(),

                mock(IncidentDisplayContextService.class),

                mock(MediaStorageService.class),

                mock(IncidentTourContextResolver.class),

                mock(com.ventourkids.features.identity.service.SchoolTourAccessService.class));

    }



    @Test

    void escalateIncident_rejectsLowerSeverity() {

        IncidentReport report = makeReport(IncidentSeverity.HIGH, IncidentStatus.ACKNOWLEDGED);

        when(incidentRepository.findById(INCIDENT_ID)).thenReturn(Optional.of(report));



        EscalateIncidentRequest request = new EscalateIncidentRequest();

        request.setNewSeverity(IncidentSeverity.LOW);

        request.setReason("Thu nghiem leo thang xuong");



        AppException ex = assertThrows(AppException.class,

                () -> service.escalateIncident(INCIDENT_ID, request, MANAGER_ID));



        assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);

        assertThat(ex.getCode()).isEqualTo("INC-004");

    }



    @Test

    void resolveIncident_rejectsOpenWithoutAcknowledge() {

        IncidentReport report = makeReport(IncidentSeverity.MEDIUM, IncidentStatus.OPEN);

        when(incidentRepository.findById(INCIDENT_ID)).thenReturn(Optional.of(report));



        ResolveIncidentRequest request = new ResolveIncidentRequest();

        request.setResolutionNote("Da xu ly xong");



        AppException ex = assertThrows(AppException.class,

                () -> service.resolveIncident(INCIDENT_ID, request, MANAGER_ID));



        assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);

        assertThat(ex.getCode()).isEqualTo("INC_MUST_ACKNOWLEDGE");

    }



    private IncidentReport makeReport(IncidentSeverity severity, IncidentStatus status) {

        IncidentReport report = new IncidentReport();

        report.setId(INCIDENT_ID);

        report.setTourId(UUID.randomUUID());

        report.setReporterId(UUID.randomUUID());

        report.setReporterRole(ReporterRole.TOUR_GUIDE);

        report.setIncidentType(IncidentType.MEDICAL);

        report.setSeverity(severity);

        report.setStatus(status);

        report.setTitle("Su co test");

        report.setIncidentTime(Instant.now());

        return report;

    }

}

