package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.dto.LastKnownLocationDto;
import com.ventourkids.features.tracking.entity.AssignmentTargetType;
import com.ventourkids.features.tracking.entity.TelemetryEvent;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.repository.TelemetryEventRepository;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import com.ventourkids.features.tracking.testutil.TelemetryTestFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LastKnownLocationServiceTest {
    private TrackerAssignmentRepository trackerAssignmentRepository;
    private TelemetryEventRepository telemetryEventRepository;
    private LastKnownLocationService service;

    @BeforeEach
    void setUp() {
        trackerAssignmentRepository = mock(TrackerAssignmentRepository.class);
        telemetryEventRepository = mock(TelemetryEventRepository.class);
        service = new LastKnownLocationService(trackerAssignmentRepository, telemetryEventRepository);
    }

    @Test
    void returnsLastKnownLocationWithComputedAge() {
        UUID studentId = UUID.randomUUID();
        UUID planId = UUID.randomUUID();
        TrackerAssignment assignment = TelemetryTestFactory.selectedStudentAssignment(planId, studentId, true, "Medical safety");
        when(trackerAssignmentRepository.findByTargetTypeAndTargetIdAndActiveTrue(eq(AssignmentTargetType.SELECTED_STUDENT), eq(studentId)))
                .thenReturn(Optional.of(assignment));

        Instant recorded = Instant.now().minus(60, ChronoUnit.SECONDS);
        TelemetryEvent event = TelemetryTestFactory.telemetry(assignment.getId(), new BigDecimal("21.0"), new BigDecimal("105.8"), recorded);
        when(telemetryEventRepository.findFirstByAssignmentIdOrderByRecordedAtDesc(eq(assignment.getId())))
                .thenReturn(Optional.of(event));

        Optional<LastKnownLocationDto> res = service.getLastKnownLocation(studentId);
        assertThat(res).isPresent();
        assertThat(res.get().lastSeenAgeSeconds()).isGreaterThanOrEqualTo(59L);
    }

    @Test
    void throwsWhenSchoolAuthorizationMissing() {
        UUID studentId = UUID.randomUUID();
        UUID planId = UUID.randomUUID();
        TrackerAssignment assignment = TelemetryTestFactory.selectedStudentAssignment(planId, studentId, false, "Medical safety");
        when(trackerAssignmentRepository.findByTargetTypeAndTargetIdAndActiveTrue(eq(AssignmentTargetType.SELECTED_STUDENT), eq(studentId)))
                .thenReturn(Optional.of(assignment));

        assertThatThrownBy(() -> service.getLastKnownLocation(studentId))
                .isInstanceOf(AppException.class)
                .extracting("code")
                .isEqualTo("TRK_SELECTED_TRACKER_AUTHORIZATION_REQUIRED");
    }

    @Test
    void throwsWhenReasonMissing() {
        UUID studentId = UUID.randomUUID();
        UUID planId = UUID.randomUUID();
        TrackerAssignment assignment = TelemetryTestFactory.selectedStudentAssignment(planId, studentId, true, "");
        when(trackerAssignmentRepository.findByTargetTypeAndTargetIdAndActiveTrue(eq(AssignmentTargetType.SELECTED_STUDENT), eq(studentId)))
                .thenReturn(Optional.of(assignment));

        assertThatThrownBy(() -> service.getLastKnownLocation(studentId))
                .isInstanceOf(AppException.class)
                .extracting("code")
                .isEqualTo("TRK_SELECTED_TRACKER_REASON_REQUIRED");
    }
}
