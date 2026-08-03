package com.ventourkids.features.tourclosing.dto;

import com.ventourkids.management.operationplan.dto.OperationPlanDetailResponse;

/**
 * Phase B result: locked checklist + plan detail after {@code completeManually}.
 */
public record CompleteTourResponse(
        TourClosingChecklistResponse checklist,
        OperationPlanDetailResponse plan
) {
}
