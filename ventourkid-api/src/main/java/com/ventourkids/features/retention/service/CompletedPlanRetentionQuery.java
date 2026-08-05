package com.ventourkids.features.retention.service;

import com.ventourkids.features.retention.entity.RetentionCategory;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Finds COMPLETED operation plans whose completion proxy ({@code updatedAt}) is past
 * the configured retention window for a category.
 */
@Service
public class CompletedPlanRetentionQuery {

    private final OperationPlanRepository operationPlanRepository;
    private final RetentionPolicyResolver policyResolver;

    public CompletedPlanRetentionQuery(
            OperationPlanRepository operationPlanRepository,
            RetentionPolicyResolver policyResolver) {
        this.operationPlanRepository = operationPlanRepository;
        this.policyResolver = policyResolver;
    }

    public List<UUID> findDuePlanIds(RetentionCategory category, Instant now) {
        Instant cutoff = now.minus(policyResolver.resolve(category).duration());
        return operationPlanRepository
                .findByStatusAndUpdatedAtLessThanEqual(OperationPlanStatus.COMPLETED, cutoff)
                .stream()
                .map(OperationPlan::getId)
                .toList();
    }
}
