package com.ventourkids.features.tracking.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public class OpsDto {

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class CreateVehicleRequest {
        private UUID operationPlanId;
        private String vehicleType;
        private UUID vehicleId;
        private Integer seatCapacity;
        private String plateNumber;
        private String driverName;
        private String driverPhone;
        private UUID tourGuideProfileId;
        private String trackerDeviceCode;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class AssignStudentToVehicleRequest {
        private UUID operationPlanId;
        private UUID operationVehicleId;
        private UUID rosterStudentId;
        private UUID assignedByAccountId;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class StartJourneyRequest {
        private UUID operationPlanId;
        private UUID operationVehicleId;
        private LocalDate serviceDate;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class AcknowledgeAlertRequest {
        private UUID alertId;
        private String note;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ResolveAlertRequest {
        private UUID alertId;
        private String resolutionNote;
        /** Web client sends `note`; mapped onto resolutionNote when present. */
        private String note;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class CreateIncidentRequest {
        private UUID tourId;
        private UUID tourInstanceId;
        private UUID operationPlanId;
        private String reporterRole;
        private String incidentType;
        private String severity;
        private String title;
        private String description;
        private Instant incidentTime;
        private String locationText;
        private Double latitude;
        private Double longitude;
        private List<UUID> affectedRosterStudentIds;
        private String idempotencyKey;
        private Boolean offlineCreated;
    }
}
