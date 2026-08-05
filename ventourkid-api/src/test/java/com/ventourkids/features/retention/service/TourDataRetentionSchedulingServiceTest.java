package com.ventourkids.features.retention.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.identity.service.AuditEventService;
import com.ventourkids.features.retention.entity.RetentionCategory;
import com.ventourkids.management.admin.entity.SystemPolicy;
import com.ventourkids.management.admin.repository.SystemPolicyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TourDataRetentionSchedulingServiceTest {

    private final SystemPolicyRepository systemPolicyRepository = mock(SystemPolicyRepository.class);
    private final AuditEventService auditEventService = mock(AuditEventService.class);
    private RetentionPolicyResolver policyResolver;
    private TourDataRetentionSchedulingService service;

    @BeforeEach
    void setUp() {
        policyResolver = new RetentionPolicyResolver(systemPolicyRepository, new ObjectMapper());
        service = new TourDataRetentionSchedulingService(policyResolver, auditEventService);
        when(systemPolicyRepository.findByCode(any())).thenReturn(Optional.empty());
    }

    @Test
    void scheduleOnTourCompleted_writesAuditWithPolicyWindows() {
        UUID planId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        Instant completedAt = Instant.parse("2026-08-05T10:00:00Z");

        service.scheduleOnTourCompleted(planId, actorId, completedAt);

        verify(auditEventService).write(
                eq("DATA_RETENTION"),
                eq("TOUR_DATA_RETENTION_SCHEDULED"),
                eq(actorId),
                eq(planId),
                eq("OPERATION_PLAN"),
                any(),
                any());
    }

    @Test
    void resolve_usesGraceHoursForFaceEnrollment() {
        SystemPolicy policy = new SystemPolicy();
        policy.setCode("FACE_ENROLLMENT");
        ObjectMapper mapper = new ObjectMapper();
        policy.setValueJsonb(mapper.createObjectNode()
                .put("retentionDays", 1)
                .put("graceHours", 24)
                .put("expirationAction", "HARD_DELETE"));
        when(systemPolicyRepository.findByCode("FACE_ENROLLMENT")).thenReturn(Optional.of(policy));

        Instant completedAt = Instant.parse("2026-08-05T00:00:00Z");
        assertThat(policyResolver.expiresAt(RetentionCategory.FACE_ENROLLMENT, completedAt))
                .isEqualTo(completedAt.plusSeconds(24 * 3600));
    }
}
