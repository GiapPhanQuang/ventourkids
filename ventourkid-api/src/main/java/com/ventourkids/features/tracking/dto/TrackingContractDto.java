package com.ventourkids.features.tracking.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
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

    /** Live location of the tour guide assigned to a vehicle (phone GPS). */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class TrackerLocationView {
        private UUID operationVehicleId;
        private UUID tourGuideId;
        private String guideName;
        private String targetType;
        private String vehicleLabel;
        private String driverName;
        private String driverPhone;
        private BigDecimal latitude;
        private BigDecimal longitude;
        private BigDecimal accuracyMeters;
        private String qualityStatus;
        /**
         * LIVE = phone still sending GPS;
         * LOST = no recent ping while the tour is still being tracked;
         * ENDED = tour completed/cancelled — tracking stopped intentionally (not an alarm).
         */
        private String freshness;
        private Integer batteryLevel;
        private Instant recordedAt;
        /** Seconds since last POSITION. UI should format this; not a network RTT. */
        private Long lastSeenAgeSeconds;
        @Builder.Default
        private List<RecentFixView> recentPositions = List.of();
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class RecentFixView {
        private BigDecimal latitude;
        private BigDecimal longitude;
        private BigDecimal accuracyMeters;
        private Instant recordedAt;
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
        private Instant completedAt;
        private String source;
        /** ARRIVED or COMPLETED for this vehicle only — not the tour-wide rollup. */
        private String progressStatus;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class AlertView {
        private UUID id;
        private UUID operationPlanId;
        private UUID tourGuideId;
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
        /** Operation plan status (e.g. IN_PROGRESS, COMPLETED). */
        private String operationStatus;
        private Instant generatedAt;
        private List<TrackerLocationView> locations;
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
