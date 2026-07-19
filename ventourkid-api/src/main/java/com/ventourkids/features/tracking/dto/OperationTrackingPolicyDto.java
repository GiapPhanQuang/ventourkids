package com.ventourkids.features.tracking.dto;

import com.ventourkids.features.tracking.entity.OperationTrackingPolicy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record OperationTrackingPolicyDto(
        UUID operationPlanId,
        int staleSeconds,
        int offlineSeconds,
        int stopSeconds,
        BigDecimal speedLimitKph,
        int checkpointRadiusMeters,
        int schoolRadiusMeters,
        int selectedStudentRadiusMeters,
        int etaDelayMinutes,
        UUID updatedByAccountId,
        Instant updatedAt) {
    public static OperationTrackingPolicyDto from(OperationTrackingPolicy value) {
        return new OperationTrackingPolicyDto(
                value.getOperationPlanId(), value.getStaleSeconds(), value.getOfflineSeconds(),
                value.getStopSeconds(), value.getSpeedLimitKph(), value.getCheckpointRadiusMeters(),
                value.getSchoolRadiusMeters(), value.getSelectedStudentRadiusMeters(),
                value.getEtaDelayMinutes(), value.getUpdatedByAccountId(), value.getUpdatedAt());
    }
}
