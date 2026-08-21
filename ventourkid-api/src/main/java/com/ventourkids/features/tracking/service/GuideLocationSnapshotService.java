package com.ventourkids.features.tracking.service;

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

    private static final Duration LIVE_WINDOW = Duration.ofMinutes(2);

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
                    LIMIT 1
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
                Object[] row = telem.get(0);
                lat = (BigDecimal) row[0];
                lng = (BigDecimal) row[1];
                accuracy = (BigDecimal) row[2];
                battery = (Integer) row[3];
                quality = (String) row[4];
                Timestamp ts = (Timestamp) row[5];
                recordedAt = ts != null ? ts.toInstant() : null;
            }
        }

        String vehicleLabel = vehicle.getPlateNumber() != null && !vehicle.getPlateNumber().isBlank()
                ? vehicle.getPlateNumber()
                : (vehicle.getExternalLabel() != null ? vehicle.getExternalLabel() : vehicle.getVehicleType());

        Long ageSeconds = null;
        String freshness = "UNKNOWN";
        if (recordedAt != null) {
            ageSeconds = Duration.between(recordedAt, Instant.now()).getSeconds();
            freshness = ageSeconds <= LIVE_WINDOW.getSeconds() ? "LIVE" : "STALE";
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
                .build();
    }

    private List<CheckpointView> loadCheckpoints(UUID operationPlanId) {
        return jdbcTemplate.query(
                """
                SELECT id, sort_order, kind, name, latitude, longitude, planned_start
                FROM operation_checkpoints
                WHERE operation_plan_id = ?
                ORDER BY sort_order ASC NULLS LAST, created_at ASC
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
                        .progressStatus(null)
                        .vehicleArrivals(List.of())
                        .build(),
                operationPlanId);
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
