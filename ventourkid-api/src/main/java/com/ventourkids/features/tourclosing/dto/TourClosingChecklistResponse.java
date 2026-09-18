package com.ventourkids.features.tourclosing.dto;

import com.ventourkids.features.tourclosing.entity.ClosingGates;
import com.ventourkids.features.tourclosing.entity.TourClosingChecklist;
import com.ventourkids.features.tourclosing.entity.TourClosingStatus;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record TourClosingChecklistResponse(
        UUID id,
        UUID operationPlanId,
        TourClosingStatus status,
        ClosingGates gates,
        Map<String, Object> reportSnapshot,
        List<Map<String, Object>> feedbacks,
        Instant completedAt,
        UUID completedBy,
        Instant createdAt,
        Instant updatedAt
) {
    public static TourClosingChecklistResponse from(TourClosingChecklist entity) {
        return new TourClosingChecklistResponse(
                entity.getId(),
                entity.getOperationPlanId(),
                entity.getStatus(),
                entity.getGates(),
                entity.getReportSnapshot(),
                entity.getFeedbacks(),
                entity.getCompletedAt(),
                entity.getCompletedBy(),
                entity.getCreatedAt(),
                entity.getUpdatedAt());
    }
}
