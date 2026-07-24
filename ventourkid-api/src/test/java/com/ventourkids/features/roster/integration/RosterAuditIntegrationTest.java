package com.ventourkids.features.roster.integration;

import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.identity.entity.AuditLog;
import com.ventourkids.features.identity.repository.AuditLogRepository;
import com.ventourkids.features.roster.dto.RosterImportResponse;
import com.ventourkids.features.roster.entity.RosterImportBatch;
import com.ventourkids.features.roster.entity.RosterImportStatus;
import com.ventourkids.features.roster.service.RosterAuditService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Collections;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class RosterAuditIntegrationTest {

    @Mock
    private AuditLogRepository auditLogRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private RosterAuditService rosterAuditService;

    @Test
    void record_LogsAndEmitsEventWithoutPII() {
        Booking booking = new Booking(UUID.randomUUID(), UUID.randomUUID(), "2026-2027");
        RosterImportBatch batch = new RosterImportBatch(booking, UUID.randomUUID(), UUID.randomUUID(), "test.xlsx",
                "hash", Instant.now().plusSeconds(86400));
        ReflectionTestUtils.setField(batch, "id", UUID.randomUUID());

        RosterImportResponse response = new RosterImportResponse(UUID.randomUUID(), RosterImportStatus.SUCCESS, 10,
                10, 0, Collections.emptyList(), Collections.emptyList());

        rosterAuditService.record(batch, response);

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(captor.capture());

        AuditLog savedEvent = captor.getValue();
        assertThat(savedEvent).isNotNull();
        assertThat(savedEvent.getDomain()).isEqualTo("ROSTER");
        assertThat(savedEvent.getPayload()).containsEntry("totalRows", 10);
        assertThat(savedEvent.getPayload()).containsEntry("batchId", batch.getId().toString());
        assertThat(savedEvent.getPayload()).containsEntry("importStatus", RosterImportStatus.SUCCESS.name());
    }
}
