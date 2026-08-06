package com.ventourkids.features.retention.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.retention.entity.RetentionCategory;
import com.ventourkids.management.admin.repository.SystemPolicyRepository;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CompletedPlanRetentionQueryTest {

    @Test
    void findDuePlanIds_usesCompletedUpdatedAtAndPolicyCutoff() {
        OperationPlanRepository planRepository = mock(OperationPlanRepository.class);
        SystemPolicyRepository systemPolicyRepository = mock(SystemPolicyRepository.class);
        when(systemPolicyRepository.findByCode(any())).thenReturn(Optional.empty());

        RetentionPolicyResolver policyResolver =
                new RetentionPolicyResolver(systemPolicyRepository, new ObjectMapper());
        CompletedPlanRetentionQuery query = new CompletedPlanRetentionQuery(planRepository, policyResolver);

        Instant now = Instant.parse("2026-08-05T12:00:00Z");
        Instant expectedCutoff = now.minusSeconds(24 * 3600);

        UUID planId = UUID.randomUUID();
        OperationPlan plan = new OperationPlan();
        plan.setId(planId);
        when(planRepository.findByStatusAndUpdatedAtLessThanEqual(
                eq(OperationPlanStatus.COMPLETED), eq(expectedCutoff)))
                .thenReturn(List.of(plan));

        assertThat(query.findDuePlanIds(RetentionCategory.FACE_ENROLLMENT, now))
                .containsExactly(planId);

        verify(planRepository).findByStatusAndUpdatedAtLessThanEqual(
                OperationPlanStatus.COMPLETED, expectedCutoff);
    }
}
