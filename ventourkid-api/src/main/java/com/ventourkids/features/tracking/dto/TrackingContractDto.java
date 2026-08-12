package com.ventourkids.features.tracking.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class TrackingContractDto {

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class RealtimeTicketRequest {
        private UUID operationPlanId;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class RealtimeTicketResponse {
        private String ticket;
        private String streamUrl;
        private Instant expiresAt;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class TrackerLocationView {
        private UUID assignmentId;
        private String targetType;
        private UUID targetId;
        private UUID deviceId;
        private String deviceCode;
        private String vehicleLabel;
        private String driverName;
        private String driverPhone;
        private String studentName;
        /** DEVICE = raw tracker coords; VEHICLE_PROXY = student shown at vehicle GPS while on bus. */
        private String locationSource;
        private UUID coLocatedVehicleId;
        private BigDecimal latitude;
        private BigDecimal longitude;
        private BigDecimal accuracyMeters;
        private String qualityStatus;
        private String signalStatus;
        private String deviceStatus;
        private Integer batteryLevel;
        private Integer signalQuality;
        private Instant recordedAt;
        private Long lastSeenAgeSeconds;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class CheckpointView {
        private UUID id;
        private Integer sortOrder;
        private String kind;
        private String name;
        private Double latitude;
        private Double longitude;
        private Instant plannedStart;
        private String progressStatus;
        private Instant arrivedAt;
        private Instant completedAt;
        @Builder.Default
        private List<CheckpointVehicleArrivalView> vehicleArrivals = List.of();
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class CheckpointVehicleArrivalView {
        private UUID operationVehicleId;
        private String vehicleLabel;
        private Instant arrivedAt;
        private String source;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class AlertView {
        private UUID id;
        private UUID operationPlanId;
        private UUID assignmentId;
        private String alertType;
        private String severity;
        private String status;
        private String title;
        private String message;
        private Instant firstOccurredAt;
        private Instant lastOccurredAt;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class TrackingSnapshotResponse {
        private UUID operationPlanId;
        private Instant generatedAt;
        private List<TrackerLocationView> locations;
        private List<Map<String, Object>> etas;
        private List<CheckpointView> checkpoints;
        private List<AlertView> activeAlerts;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class OperationSummaryView {
        private UUID operationPlanId;
        private String status;
        private String schoolName;
        private String tourName;
        private LocalDate tourDate;
        private boolean managerClaimable;
        private String keyword;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class StaffClaimResponse {
        private UUID operationPlanId;
        private UUID accountId;
        private String role;
        private Instant claimedAt;
    }
}
