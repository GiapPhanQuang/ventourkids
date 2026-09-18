package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.dto.TrackingContractDto;
import com.ventourkids.features.tracking.dto.TrackingContractDto.AlertView;
import com.ventourkids.features.tracking.dto.TrackingContractDto.CheckpointView;
import com.ventourkids.features.tracking.dto.TrackingContractDto.TrackerLocationView;
import com.ventourkids.features.tracking.dto.TrackingContractDto.TrackingSnapshotResponse;
import com.ventourkids.features.tracking.entity.TrackingAlert;
import com.ventourkids.features.tracking.repository.TrackingAlertRepository;
import com.ventourkids.features.tracking.repository.TrackingQueryJdbcRepository;
import com.ventourkids.features.tracking.repository.TrackingQueryJdbcRepository.TelemetryPositionRow;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class GuideLocationSnapshotService {

    private static final Duration SIGNAL_WINDOW = Duration.ofSeconds(90);

    private final OperationVehicleRepository operationVehicleRepository;
    private final OperationPlanRepository operationPlanRepository;
    private final TrackingAlertRepository trackingAlertRepository;
    private final TrackingQueryJdbcRepository trackingQueryRepository;

    @Transactional(readOnly = true)
    public TrackingSnapshotResponse snapshot(UUID operationPlanId, Authentication authentication) {
        String operationStatus = resolveOperationStatus(operationPlanId);
        Set<UUID> allowedVehicles = allowedVehiclesForViewer(operationPlanId, authentication);
        List<TrackerLocationView> locations =
                locationsForPlan(operationPlanId, allowedVehicles);
        Set<UUID> allowedGuideIds = locations.stream()
                .map(TrackerLocationView::getTourGuideId)
                .filter(id -> id != null)
                .collect(Collectors.toSet());
        List<AlertView> alerts = trackingAlertRepository
                .findByOperationPlanIdAndStatus(operationPlanId, "OPEN")
                .stream()
                .filter(alert -> allowedVehicles == null
                        || alert.getTourGuideId() == null
                        || allowedGuideIds.contains(alert.getTourGuideId()))
                .map(this::toAlertView)
                .toList();
        List<CheckpointView> checkpoints = loadCheckpoints(operationPlanId, allowedVehicles);

        return TrackingSnapshotResponse.builder()
                .operationPlanId(operationPlanId)
                .operationStatus(operationStatus)
                .generatedAt(Instant.now())
                .locations(locations)
                .checkpoints(checkpoints)
                .activeAlerts(alerts)
                .build();
    }

    @Transactional(readOnly = true)
    public List<TrackerLocationView> locationsForPlan(UUID operationPlanId, Authentication authentication) {
        return locationsForPlan(
                operationPlanId,
                allowedVehiclesForViewer(operationPlanId, authentication));
    }

    private List<TrackerLocationView> locationsForPlan(
            UUID operationPlanId,
            Set<UUID> allowedVehicles) {
        boolean trackingEnded = isTrackingEnded(resolveOperationStatus(operationPlanId));
        List<OperationVehicle> vehicles =
                operationVehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(operationPlanId);

        if (allowedVehicles != null) {
            vehicles = vehicles.stream()
                    .filter(v -> allowedVehicles.contains(v.getId()))
                    .toList();
        }

        List<TrackerLocationView> result = new ArrayList<>();
        for (OperationVehicle vehicle : vehicles) {
            result.add(toLocationView(vehicle, trackingEnded));
        }
        return result;
    }

    private TrackerLocationView toLocationView(OperationVehicle vehicle, boolean trackingEnded) {
        String guideName = null;
        Instant recordedAt = null;
        BigDecimal lat = null;
        BigDecimal lng = null;
        BigDecimal accuracy = null;
        Integer battery = null;
        String quality = null;
        List<TrackingContractDto.RecentFixView> recentPositions = List.of();

        if (vehicle.getTourGuideProfileId() != null) {
            guideName = trackingQueryRepository.findGuideFullName(vehicle.getTourGuideProfileId())
                    .orElse(null);

            List<TelemetryPositionRow> telem = trackingQueryRepository.findLatestTelemetryPositions(
                    vehicle.getOperationPlanId(), vehicle.getTourGuideProfileId());
            if (!telem.isEmpty()) {
                List<TrackingContractDto.RecentFixView> fixes = new ArrayList<>();
                for (TelemetryPositionRow row : telem) {
                    fixes.add(TrackingContractDto.RecentFixView.builder()
                            .latitude(row.latitude())
                            .longitude(row.longitude())
                            .accuracyMeters(row.accuracyMeters())
                            .recordedAt(row.recordedAt())
                            .build());
                }
                recentPositions = fixes;
                TelemetryPositionRow latest = telem.get(0);
                lat = latest.latitude();
                lng = latest.longitude();
                accuracy = latest.accuracyMeters();
                battery = latest.batteryLevel();
                quality = latest.qualityStatus();
                recordedAt = latest.recordedAt();
            }
        }

        String vehicleLabel = vehicle.getPlateNumber() != null && !vehicle.getPlateNumber().isBlank()
                ? vehicle.getPlateNumber()
                : (vehicle.getExternalLabel() != null ? vehicle.getExternalLabel() : vehicle.getVehicleType());

        Long ageSeconds = null;
        String freshness = "LOST";
        if (trackingEnded) {
            freshness = "ENDED";
            if (recordedAt != null) {
                ageSeconds = Duration.between(recordedAt, Instant.now()).getSeconds();
            }
        } else if (recordedAt != null) {
            ageSeconds = Duration.between(recordedAt, Instant.now()).getSeconds();
            freshness = ageSeconds <= SIGNAL_WINDOW.getSeconds() ? "LIVE" : "LOST";
        }

        return TrackerLocationView.builder()
                .operationVehicleId(vehicle.getId())
                .tourGuideId(vehicle.getTourGuideProfileId())
                .guideName(guideName)
                .targetType("TOUR_GUIDE")
                .vehicleLabel(vehicleLabel)
                .driverName(vehicle.getDriverName())
                .driverPhone(vehicle.getDriverPhone())
                .latitude(lat)
                .longitude(lng)
                .accuracyMeters(accuracy)
                .qualityStatus(quality)
                .freshness(freshness)
                .batteryLevel(battery)
                .recordedAt(recordedAt)
                .lastSeenAgeSeconds(ageSeconds)
                .recentPositions(recentPositions)
                .build();
    }

    private String resolveOperationStatus(UUID operationPlanId) {
        return operationPlanRepository.findById(operationPlanId)
                .map(OperationPlan::getStatus)
                .map(Enum::name)
                .orElse(null);
    }

    static boolean isTrackingEnded(String operationStatus) {
        if (operationStatus == null || operationStatus.isBlank()) {
            return false;
        }
        try {
            OperationPlanStatus status = OperationPlanStatus.valueOf(operationStatus.trim().toUpperCase());
            return status == OperationPlanStatus.COMPLETED || status == OperationPlanStatus.CANCELLED;
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }

    private List<CheckpointView> loadCheckpoints(UUID operationPlanId, Set<UUID> allowedVehicles) {
        List<CheckpointView> checkpoints = new ArrayList<>(
                trackingQueryRepository.findCheckpointsWithProgress(operationPlanId));
        if (allowedVehicles != null) {
            for (CheckpointView checkpoint : checkpoints) {
                List<TrackingContractDto.CheckpointVehicleArrivalView> scoped =
                        checkpoint.getVehicleArrivals() == null
                                ? List.of()
                                : checkpoint.getVehicleArrivals().stream()
                                        .filter(arrival -> arrival.getOperationVehicleId() != null
                                                && allowedVehicles.contains(arrival.getOperationVehicleId()))
                                        .toList();
                checkpoint.setVehicleArrivals(scoped);
            }
        }
        applyVehicleScopedProgress(checkpoints);
        return checkpoints;
    }

    /**
     * CURRENT / ARRIVED / COMPLETED / PENDING from remaining {@code vehicleArrivals}.
     * Parent/teacher snapshots therefore follow their bus, not the first bus on the tour.
     */
    static void applyVehicleScopedProgress(List<CheckpointView> checkpoints) {
        boolean foundActive = false;
        for (CheckpointView checkpoint : checkpoints) {
            List<TrackingContractDto.CheckpointVehicleArrivalView> arrivals =
                    checkpoint.getVehicleArrivals() == null ? List.of() : checkpoint.getVehicleArrivals();
            Instant earliestArrival = null;
            Instant earliestCompleted = null;
            boolean anyCompleted = false;
            boolean anyArrived = false;
            for (TrackingContractDto.CheckpointVehicleArrivalView arrival : arrivals) {
                if ("COMPLETED".equalsIgnoreCase(arrival.getProgressStatus())
                        || arrival.getCompletedAt() != null) {
                    anyCompleted = true;
                }
                if ("ARRIVED".equalsIgnoreCase(arrival.getProgressStatus())
                        || arrival.getArrivedAt() != null) {
                    anyArrived = true;
                }
                if (arrival.getArrivedAt() != null
                        && (earliestArrival == null || arrival.getArrivedAt().isBefore(earliestArrival))) {
                    earliestArrival = arrival.getArrivedAt();
                }
                if (arrival.getCompletedAt() != null
                        && (earliestCompleted == null || arrival.getCompletedAt().isBefore(earliestCompleted))) {
                    earliestCompleted = arrival.getCompletedAt();
                }
            }
            checkpoint.setArrivedAt(earliestArrival);
            checkpoint.setCompletedAt(earliestCompleted);
            if (anyCompleted) {
                checkpoint.setProgressStatus("COMPLETED");
                continue;
            }
            if (anyArrived || earliestArrival != null) {
                checkpoint.setProgressStatus("ARRIVED");
                foundActive = true;
                continue;
            }
            if (!foundActive) {
                checkpoint.setProgressStatus("CURRENT");
                foundActive = true;
            } else {
                checkpoint.setProgressStatus("PENDING");
            }
        }
    }

    private AlertView toAlertView(TrackingAlert alert) {
        return AlertView.builder()
                .id(alert.getId())
                .operationPlanId(alert.getOperationPlanId())
                .tourGuideId(alert.getTourGuideId())
                .alertType(alert.getAlertType())
                .severity(alert.getSeverity())
                .status(alert.getStatus())
                .title(alert.getTitle())
                .message(alert.getMessage())
                .firstOccurredAt(alert.getFirstOccurredAt())
                .lastOccurredAt(alert.getLastOccurredAt())
                .build();
    }

    /**
     * null = staff/guide (all vehicles). Empty set = parent/teacher with no assigned bus.
     */
    private Set<UUID> allowedVehiclesForViewer(UUID operationPlanId, Authentication authentication) {
        if (!isVehicleScopedViewer(authentication)) {
            return null;
        }
        return trackingQueryRepository.findViewerVisibleVehicleIds(
                operationPlanId, UUID.fromString(authentication.getName()));
    }

    private boolean isVehicleScopedViewer(Authentication authentication) {
        if (authentication == null) {
            return false;
        }
        Set<String> roles = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .map(code -> code.startsWith("ROLE_") ? code.substring(5) : code)
                .collect(Collectors.toSet());
        if (roles.stream().anyMatch(r ->
                r.contains("TOUR_MANAGER") || r.contains("OPERATOR") || r.contains("ADMIN")
                        || r.contains("TOUR_GUIDE"))) {
            return false;
        }
        return roles.contains("PARENT") || roles.contains("TEACHER") || roles.contains("HOMEROOM_TEACHER");
    }
}
