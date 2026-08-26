package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.dto.TrackingContractDto;
import com.ventourkids.features.tracking.dto.TrackingContractDto.AlertView;
import com.ventourkids.features.tracking.dto.TrackingContractDto.CheckpointView;
import com.ventourkids.features.tracking.dto.TrackingContractDto.TrackerLocationView;
import com.ventourkids.features.tracking.dto.TrackingContractDto.TrackingSnapshotResponse;
import com.ventourkids.features.tracking.entity.TrackingAlert;
import com.ventourkids.features.tracking.repository.TrackingAlertRepository;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Snapshot of live guide-phone locations keyed by operation vehicle assignment.
 */
@Service
@RequiredArgsConstructor
public class GuideLocationSnapshotService {

    /**
     * Phone GPS is binary: LIVE or LOST.
     * Guide app heartbeats every ~40s, so missing two heartbeats means the phone stopped sending.
     */
    private static final Duration SIGNAL_WINDOW = Duration.ofSeconds(90);

    private final OperationVehicleRepository operationVehicleRepository;
    private final TrackingAlertRepository trackingAlertRepository;
    private final JdbcTemplate jdbcTemplate;

    @Transactional(readOnly = true)
    public TrackingSnapshotResponse snapshot(UUID operationPlanId, Authentication authentication) {
        List<TrackerLocationView> locations = locationsForPlan(operationPlanId, authentication);
        List<AlertView> alerts = trackingAlertRepository
                .findByOperationPlanIdAndStatus(operationPlanId, "OPEN")
                .stream()
                .map(this::toAlertView)
                .toList();
        List<CheckpointView> checkpoints = loadCheckpoints(operationPlanId);

        return TrackingSnapshotResponse.builder()
                .operationPlanId(operationPlanId)
                .generatedAt(Instant.now())
                .locations(locations)
                .checkpoints(checkpoints)
                .activeAlerts(alerts)
                .build();
    }

    @Transactional(readOnly = true)
    public List<TrackerLocationView> locationsForPlan(UUID operationPlanId, Authentication authentication) {
        List<OperationVehicle> vehicles =
                operationVehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(operationPlanId);

        Set<UUID> parentVehicleIds = null;
        if (isParentOnly(authentication)) {
            parentVehicleIds = loadParentVisibleVehicleIds(operationPlanId, UUID.fromString(authentication.getName()));
            Set<UUID> allowed = parentVehicleIds;
            vehicles = vehicles.stream()
                    .filter(v -> allowed.contains(v.getId()))
                    .toList();
        }

        List<TrackerLocationView> result = new ArrayList<>();
        for (OperationVehicle vehicle : vehicles) {
            result.add(toLocationView(vehicle));
        }
        return result;
    }

    private TrackerLocationView toLocationView(OperationVehicle vehicle) {
        String guideName = null;
        Instant recordedAt = null;
        BigDecimal lat = null;
        BigDecimal lng = null;
        BigDecimal accuracy = null;
        Integer battery = null;
        String quality = null;
        List<TrackingContractDto.RecentFixView> recentPositions = List.of();

        if (vehicle.getTourGuideProfileId() != null) {
            List<Object[]> guideRows = jdbcTemplate.query(
                    """
                    SELECT a.full_name
                    FROM user_profiles up
                    JOIN accounts a ON a.id = up.account_id
                    WHERE up.id = ?
                    """,
                    (rs, rowNum) -> new Object[]{rs.getString(1)},
                    vehicle.getTourGuideProfileId());
            if (!guideRows.isEmpty()) {
                guideName = (String) guideRows.get(0)[0];
            }

            List<Object[]> telem = jdbcTemplate.query(
                    """
                    SELECT latitude, longitude, accuracy_meters, battery_level, quality_status, recorded_at
                    FROM telemetry_events
                    WHERE operation_plan_id = ?
                      AND tour_guide_id = ?
                      AND event_type = 'POSITION'
                      AND latitude IS NOT NULL
                    ORDER BY recorded_at DESC
                    LIMIT 5
                    """,
                    (rs, rowNum) -> new Object[]{
                            rs.getBigDecimal("latitude"),
                            rs.getBigDecimal("longitude"),
                            rs.getBigDecimal("accuracy_meters"),
                            rs.getObject("battery_level") != null ? rs.getInt("battery_level") : null,
                            rs.getString("quality_status"),
                            rs.getTimestamp("recorded_at")
                    },
                    vehicle.getOperationPlanId(),
                    vehicle.getTourGuideProfileId());
            if (!telem.isEmpty()) {
                List<TrackingContractDto.RecentFixView> fixes = new ArrayList<>();
                for (Object[] row : telem) {
                    Timestamp ts = (Timestamp) row[5];
                    fixes.add(TrackingContractDto.RecentFixView.builder()
                            .latitude((BigDecimal) row[0])
                            .longitude((BigDecimal) row[1])
                            .accuracyMeters((BigDecimal) row[2])
                            .recordedAt(ts != null ? ts.toInstant() : null)
                            .build());
                }
                recentPositions = fixes;
                Object[] latest = telem.get(0);
                lat = (BigDecimal) latest[0];
                lng = (BigDecimal) latest[1];
                accuracy = (BigDecimal) latest[2];
                battery = (Integer) latest[3];
                quality = (String) latest[4];
                Timestamp ts = (Timestamp) latest[5];
                recordedAt = ts != null ? ts.toInstant() : null;
            }
        }

        String vehicleLabel = vehicle.getPlateNumber() != null && !vehicle.getPlateNumber().isBlank()
                ? vehicle.getPlateNumber()
                : (vehicle.getExternalLabel() != null ? vehicle.getExternalLabel() : vehicle.getVehicleType());

        Long ageSeconds = null;
        String freshness = "LOST";
        if (recordedAt != null) {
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

    private List<CheckpointView> loadCheckpoints(UUID operationPlanId) {
        List<CheckpointView> checkpoints = jdbcTemplate.query(
                """
                SELECT
                    oc.id,
                    oc.sort_order,
                    oc.kind,
                    oc.name,
                    oc.latitude,
                    oc.longitude,
                    oc.planned_start,
                    CASE
                        WHEN COUNT(*) FILTER (WHERE e.event_type = 'DEPARTURE') > 0 THEN 'COMPLETED'
                        WHEN COUNT(*) FILTER (WHERE e.event_type = 'ARRIVAL') > 0 THEN 'ARRIVED'
                        ELSE NULL
                    END AS progress_status,
                    MIN(e.occurred_at) FILTER (WHERE e.event_type = 'ARRIVAL') AS arrived_at,
                    MIN(e.occurred_at) FILTER (WHERE e.event_type = 'DEPARTURE') AS completed_at
                FROM operation_checkpoints oc
                LEFT JOIN vehicle_journeys vj
                  ON vj.operation_plan_id = oc.operation_plan_id
                 AND COALESCE(vj.status, '') <> 'CANCELLED'
                LEFT JOIN operation_checkpoint_events e
                  ON e.journey_id = vj.id
                 AND e.checkpoint_id = oc.id
                WHERE oc.operation_plan_id = ?
                GROUP BY oc.id
                ORDER BY oc.sort_order ASC NULLS LAST, oc.created_at ASC
                """,
                (rs, rowNum) -> CheckpointView.builder()
                        .id(rs.getObject("id", UUID.class))
                        .sortOrder(rs.getObject("sort_order") != null ? rs.getInt("sort_order") : null)
                        .kind(rs.getString("kind"))
                        .name(rs.getString("name"))
                        .latitude(rs.getObject("latitude") != null ? rs.getDouble("latitude") : null)
                        .longitude(rs.getObject("longitude") != null ? rs.getDouble("longitude") : null)
                        .plannedStart(rs.getTimestamp("planned_start") != null
                                ? rs.getTimestamp("planned_start").toInstant() : null)
                        .progressStatus(rs.getString("progress_status"))
                        .arrivedAt(rs.getTimestamp("arrived_at") != null
                                ? rs.getTimestamp("arrived_at").toInstant() : null)
                        .completedAt(rs.getTimestamp("completed_at") != null
                                ? rs.getTimestamp("completed_at").toInstant() : null)
                        .vehicleArrivals(List.of())
                        .build(),
                operationPlanId);
        boolean markedCurrent = false;
        for (CheckpointView checkpoint : checkpoints) {
            String status = checkpoint.getProgressStatus();
            if ("COMPLETED".equalsIgnoreCase(status) || "ARRIVED".equalsIgnoreCase(status)) {
                if ("ARRIVED".equalsIgnoreCase(status)) {
                    markedCurrent = true;
                }
                continue;
            }
            if (!markedCurrent) {
                checkpoint.setProgressStatus("CURRENT");
                markedCurrent = true;
            } else {
                checkpoint.setProgressStatus("PENDING");
            }
        }
        return checkpoints;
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

    private boolean isParentOnly(Authentication authentication) {
        if (authentication == null) {
            return false;
        }
        Set<String> roles = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());
        boolean isParent = roles.contains("PARENT") || roles.contains("ROLE_PARENT");
        if (!isParent) {
            return false;
        }
        // Broader staff roles on the same account should see the full plan.
        return roles.stream().noneMatch(r ->
                r.contains("TOUR_MANAGER") || r.contains("OPERATOR") || r.contains("ADMIN")
                        || r.contains("TOUR_GUIDE") || r.contains("TRACKING"));
    }

    private Set<UUID> loadParentVisibleVehicleIds(UUID operationPlanId, UUID accountId) {
        List<UUID> ids = jdbcTemplate.query(
                """
                SELECT DISTINCT ovr.operation_vehicle_id
                FROM operation_vehicle_rosters ovr
                JOIN booking_roster_students brs ON brs.id = ovr.roster_student_id
                JOIN parent_links pl ON pl.roster_student_id = brs.id
                JOIN user_profiles pp ON pp.id = pl.parent_profile_id AND pp.role_type = 'PARENT'
                WHERE ovr.operation_plan_id = ?
                  AND ovr.active = true
                  AND pp.account_id = ?
                """,
                (rs, rowNum) -> rs.getObject(1, UUID.class),
                operationPlanId,
                accountId);
        return new HashSet<>(ids);
    }
}
