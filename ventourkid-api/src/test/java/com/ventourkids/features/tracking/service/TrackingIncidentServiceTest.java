package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.tracking.dto.OpsDto.CreateIncidentRequest;
import com.ventourkids.features.tracking.entity.IncidentReport;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import com.ventourkids.features.tracking.repository.TrackingIncidentReportRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link TrackingIncidentService} — tạo/giải quyết sự cố tracking + snapshot vị trí.
 */
@ExtendWith(MockitoExtension.class)
class TrackingIncidentServiceTest {

    @Mock
    private TrackingIncidentReportRepository incidentReportRepository;
    @Mock
    private TrackerAssignmentRepository trackerAssignmentRepository;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private TrackingIncidentService service;

    private final UUID reporter = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new TrackingIncidentService(incidentReportRepository, trackerAssignmentRepository, objectMapper);
    }

    @Test
    void createIncident_idempotencyKeyHit_returnsExistingWithoutSaving() {
        IncidentReport existing = IncidentReport.builder().id(UUID.randomUUID()).status("OPEN").build();
        when(incidentReportRepository.findByIdempotencyKey("k-1")).thenReturn(Optional.of(existing));

        CreateIncidentRequest request = CreateIncidentRequest.builder()
                .idempotencyKey("k-1").incidentType("MEDICAL").title("x").build();

        IncidentReport result = service.createIncident(request, reporter);

        assertThat(result).isSameAs(existing);
        verify(incidentReportRepository, never()).save(any());
    }

    @Test
    void createIncident_new_buildsOpenIncidentWithDefaults() {
        when(incidentReportRepository.save(any(IncidentReport.class))).thenAnswer(i -> i.getArgument(0));

        CreateIncidentRequest request = CreateIncidentRequest.builder()
                .incidentType("SAFETY").title("Ngã").description("desc").build();

        IncidentReport result = service.createIncident(request, reporter);

        assertThat(result.getStatus()).isEqualTo("OPEN");
        assertThat(result.getReporterRole()).isEqualTo("STAFF"); // default khi null
        assertThat(result.getReporterId()).isEqualTo(reporter);
        assertThat(result.getAffectedStudentIds()).isEqualTo("[]");
        assertThat(result.getTrackingSnapshots()).isEqualTo("[]");
    }

    @Test
    void createIncident_withPlan_embedsTrackerSnapshots() {
        UUID planId = UUID.randomUUID();
        TrackerAssignment assignment = TrackerAssignment.builder()
                .id(UUID.randomUUID()).lastLocation("{\"lat\":10.5,\"lng\":106.6}").build();
        when(trackerAssignmentRepository.findByOperationPlanIdAndActiveTrue(planId))
                .thenReturn(List.of(assignment));
        when(incidentReportRepository.save(any(IncidentReport.class))).thenAnswer(i -> i.getArgument(0));

        CreateIncidentRequest request = CreateIncidentRequest.builder()
                .operationPlanId(planId).incidentType("SAFETY").title("x").build();

        IncidentReport result = service.createIncident(request, reporter);

        assertThat(result.getTrackingSnapshots()).contains("10.5").contains("106.6");
    }

    @Test
    void getIncidentsByPlan_delegatesToRepository() {
        UUID planId = UUID.randomUUID();
        IncidentReport report = IncidentReport.builder().id(UUID.randomUUID()).build();
        when(incidentReportRepository.findByOperationPlanId(planId)).thenReturn(List.of(report));

        assertThat(service.getIncidentsByPlan(planId)).containsExactly(report);
    }

    @Test
    void resolveIncident_found_marksResolved() {
        UUID incidentId = UUID.randomUUID();
        UUID resolver = UUID.randomUUID();
        IncidentReport incident = IncidentReport.builder().id(incidentId).status("OPEN").build();
        when(incidentReportRepository.findById(incidentId)).thenReturn(Optional.of(incident));
        when(incidentReportRepository.save(any(IncidentReport.class))).thenAnswer(i -> i.getArgument(0));

        IncidentReport result = service.resolveIncident(incidentId, "đã xử lý", resolver);

        assertThat(result.getStatus()).isEqualTo("RESOLVED");
        assertThat(result.getResolvedBy()).isEqualTo(resolver);
        assertThat(result.getResolutionNote()).isEqualTo("đã xử lý");
        assertThat(result.getResolvedAt()).isNotNull();
    }

    @Test
    void resolveIncident_notFound_throws() {
        UUID incidentId = UUID.randomUUID();
        when(incidentReportRepository.findById(incidentId)).thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class,
                () -> service.resolveIncident(incidentId, "note", UUID.randomUUID()));
    }
}
