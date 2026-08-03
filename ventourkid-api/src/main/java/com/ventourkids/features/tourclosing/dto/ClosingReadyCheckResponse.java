package com.ventourkids.features.tourclosing.dto;

import com.ventourkids.features.tourclosing.entity.TourClosingStatus;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public record ClosingReadyCheckResponse(
        UUID operationPlanId,
        TourClosingStatus status,
        boolean ready,
        Map<String, Boolean> hardGates,
        boolean reportGateOk,
        List<String> failedGates
) {
}
