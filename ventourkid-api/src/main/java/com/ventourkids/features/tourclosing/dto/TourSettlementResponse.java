package com.ventourkids.features.tourclosing.dto;

import com.ventourkids.features.tourclosing.entity.TourSettlementOutcome;
import com.ventourkids.features.tourclosing.entity.TourSettlementStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record TourSettlementResponse(
        UUID id,
        UUID operationPlanId,
        UUID bookingId,
        UUID contractId,
        Map<String, Object> contracted,
        Map<String, Object> actual,
        Map<String, Object> billed,
        BigDecimal deltaAmount,
        TourSettlementStatus status,
        TourSettlementOutcome outcome,
        String note,
        boolean hasActualHeadcount,
        int actualVehicleCount,
        List<Map<String, Object>> evidence,
        UUID confirmedBy,
        Instant confirmedAt,
        Instant updatedAt,
        boolean appendixGenerated
) {
}
