package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.dto.TrackingAuditEventDto;
import com.ventourkids.features.tracking.entity.AssignmentTargetType;
import com.ventourkids.features.tracking.entity.TrackingAuditAction;
import com.ventourkids.features.tracking.entity.TrackingAuditEvent;
import com.ventourkids.features.tracking.repository.TrackingAuditEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TrackingAuditPersistenceServiceTest {
    private TrackingAuditEventRepository repository;
    private TrackingAuditPersistenceService service;

    @BeforeEach
    void setUp() {
        repository = mock(TrackingAuditEventRepository.class);
        service = new TrackingAuditPersistenceService(repository);
        when(repository.save(any(TrackingAuditEvent.class))).thenAnswer(invocation -> {
            TrackingAuditEvent event = invocation.getArgument(0);
            if (event.getId() == null) event.setId(UUID.randomUUID());
            return event;
        });
    }

    @Test
    void writesAllowedEventWithReason() {
        UUID actorId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        TrackingAuditEventDto dto = service.record(actorId, "TOUR_GUIDE", UUID.randomUUID(),
                AssignmentTargetType.SELECTED_STUDENT, studentId, UUID.randomUUID(),
                TrackingAuditAction.VIEW_SELECTED_STUDENT_TRAIL, "Safety incident check", "ALLOWED", "/api/v1/tracking/students/trail");

        assertThat(dto.result()).isEqualTo("ALLOWED");
        assertThat(dto.reason()).isEqualTo("Safety incident check");

        ArgumentCaptor<TrackingAuditEvent> captor = ArgumentCaptor.forClass(TrackingAuditEvent.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getAction()).isEqualTo(TrackingAuditAction.VIEW_SELECTED_STUDENT_TRAIL);
    }

    @Test
    void writesDeniedEventWhenForbidden() {
        UUID actorId = UUID.randomUUID();
        TrackingAuditEventDto dto = service.record(actorId, "TOUR_GUIDE", UUID.randomUUID(),
                AssignmentTargetType.SELECTED_STUDENT, UUID.randomUUID(), UUID.randomUUID(),
                TrackingAuditAction.VIEW_SELECTED_STUDENT_TRAIL, "Safety check", "DENIED", "/api/v1/tracking/students/trail");

        assertThat(dto.result()).isEqualTo("DENIED");
    }

    @Test
    void throwsWhenReasonMissingForTrailOrRawTelemetry() {
        assertThatThrownBy(() -> service.record(UUID.randomUUID(), "TOUR_GUIDE", null,
                AssignmentTargetType.SELECTED_STUDENT, UUID.randomUUID(), UUID.randomUUID(),
                TrackingAuditAction.VIEW_SELECTED_STUDENT_TRAIL, "", "ALLOWED", null))
                .isInstanceOf(AppException.class)
                .extracting("code")
                .isEqualTo("TRK_AUDIT_REASON_REQUIRED");
    }

    @Test
    void recordsDeniedSensitiveAccessWithoutReason() {
        service.record(UUID.randomUUID(), "TOUR_GUIDE", null,
                AssignmentTargetType.SELECTED_STUDENT, UUID.randomUUID(), UUID.randomUUID(),
                TrackingAuditAction.VIEW_SELECTED_STUDENT_TRAIL, null, "DENIED", null);

        verify(repository).save(any(TrackingAuditEvent.class));
    }
}
