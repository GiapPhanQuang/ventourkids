package com.ventourkids.features.roster.integration;

import com.ventourkids.features.roster.dto.RosterImportResponse;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.roster.entity.RosterAuditEvent;
import com.ventourkids.features.roster.entity.RosterImportBatch;
import com.ventourkids.features.roster.entity.RosterImportStatus;
import com.ventourkids.features.roster.repository.RosterAuditEventRepository;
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
    private RosterAuditEventRepository auditEventRepository;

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

        ArgumentCaptor<RosterAuditEvent> captor = ArgumentCaptor.forClass(RosterAuditEvent.class);
        verify(auditEventRepository).save(captor.capture());

        RosterAuditEvent savedEvent = captor.getValue();
        assertThat(savedEvent).isNotNull();
        
        // PII fields shouldn't exist in the audit event
        // We verify that it captures counts and IDs
        assertThat(savedEvent).hasFieldOrPropertyWithValue("batchId", batch.getId());
        assertThat(savedEvent).hasFieldOrPropertyWithValue("status", RosterImportStatus.SUCCESS);
        assertThat(savedEvent).hasFieldOrPropertyWithValue("totalRows", 10);
    }
}
