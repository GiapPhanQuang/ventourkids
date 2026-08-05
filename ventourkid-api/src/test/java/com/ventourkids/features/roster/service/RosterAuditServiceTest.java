package com.ventourkids.features.roster.service;

import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.identity.entity.AuditLog;
import com.ventourkids.features.identity.repository.AuditLogRepository;
import com.ventourkids.features.roster.dto.RosterImportResponse;
import com.ventourkids.features.roster.entity.RosterAuditAction;
import com.ventourkids.features.roster.entity.RosterImportBatch;
import com.ventourkids.features.roster.entity.RosterImportStatus;
import com.ventourkids.features.roster.event.RosterImportedEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link RosterAuditService} — ghi audit_logs PII-free + phát sự kiện import.
 */
@ExtendWith(MockitoExtension.class)
class RosterAuditServiceTest {

    @Mock
    private AuditLogRepository auditLogRepository;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private RosterAuditService service;

    private final UUID batchId = UUID.randomUUID();
    private final UUID bookingId = UUID.randomUUID();
    private final UUID schoolId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new RosterAuditService(auditLogRepository, eventPublisher);
    }

    private RosterImportBatch batch(UUID uploader) {
        RosterImportBatch batch = org.mockito.Mockito.mock(RosterImportBatch.class);
        when(batch.getId()).thenReturn(batchId);
        when(batch.getBookingId()).thenReturn(bookingId);
        when(batch.getSchoolId()).thenReturn(schoolId);
        if (uploader != null) {
            when(batch.getUploadedByAccountId()).thenReturn(uploader);
        }
        return batch;
    }

    private RosterImportResponse response(RosterImportStatus status) {
        return new RosterImportResponse(batchId, status, 10, 9, 1, List.of(), List.of());
    }

    @Test
    void record_completed_writesCompletedAuditAndPublishesEvent() {
        UUID uploader = UUID.randomUUID();
        service.record(batch(uploader), response(RosterImportStatus.SUCCESS));

        ArgumentCaptor<AuditLog> logCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(logCaptor.capture());
        assertThat(logCaptor.getValue().getAction()).isEqualTo(RosterAuditAction.IMPORT_COMPLETED.name());
        assertThat(logCaptor.getValue().getPayload()).containsEntry("importStatus", "SUCCESS");

        ArgumentCaptor<RosterImportedEvent> evCaptor = ArgumentCaptor.forClass(RosterImportedEvent.class);
        verify(eventPublisher).publishEvent(evCaptor.capture());
        assertThat(evCaptor.getValue().status()).isEqualTo(RosterImportStatus.SUCCESS);
        assertThat(evCaptor.getValue().totalRows()).isEqualTo(10);
        assertThat(evCaptor.getValue().failedRows()).isEqualTo(1);
    }

    @Test
    void record_failed_writesFailedAuditAction() {
        service.record(batch(UUID.randomUUID()), response(RosterImportStatus.FAILED));

        ArgumentCaptor<AuditLog> logCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(logCaptor.capture());
        assertThat(logCaptor.getValue().getAction()).isEqualTo(RosterAuditAction.IMPORT_FAILED.name());
    }

    @Test
    void recordDenied_writesDeniedWithReasonCode_noEvent() {
        Booking booking = org.mockito.Mockito.mock(Booking.class);
        when(booking.getId()).thenReturn(bookingId);
        when(booking.getSchoolId()).thenReturn(schoolId);

        service.recordDenied(booking, UUID.randomUUID());

        ArgumentCaptor<AuditLog> logCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(logCaptor.capture());
        assertThat(logCaptor.getValue().getAction()).isEqualTo(RosterAuditAction.IMPORT_DENIED.name());
        assertThat(logCaptor.getValue().getPayload())
                .containsEntry("reasonCode", "ROSTER_UNAUTHORIZED_BOOKING_ACCESS");
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void recordRetention_writesAnonymizedAudit_noEvent() {
        service.recordRetention(batch(null), 5, RosterAuditAction.ROSTER_ANONYMIZED);

        ArgumentCaptor<AuditLog> logCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(logCaptor.capture());
        assertThat(logCaptor.getValue().getAction()).isEqualTo(RosterAuditAction.ROSTER_ANONYMIZED.name());
        assertThat(logCaptor.getValue().getPayload())
                .containsEntry("importStatus", RosterImportStatus.ANONYMIZED.name())
                .containsEntry("totalRows", 5);
        verifyNoInteractions(eventPublisher);
    }
}
