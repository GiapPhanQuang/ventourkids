package com.ventourkids.features.tracking.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * While a tour is IN_PROGRESS, phone GPS is binary: a POSITION in the last ~90s (two missed
 * 40s heartbeats) or lost. Raises {@code GPS_SIGNAL_LOST} without waiting for the guide to tap.
 */
@Service
public class GpsSignalWatchService {

    static final Duration SIGNAL_WINDOW = Duration.ofSeconds(90);
    private static final Duration STARTUP_GRACE = Duration.ofSeconds(90);

    private static final Logger log = LoggerFactory.getLogger(GpsSignalWatchService.class);

    private final JdbcTemplate jdbcTemplate;
    private final TrackingAlertService trackingAlertService;

    public GpsSignalWatchService(JdbcTemplate jdbcTemplate, TrackingAlertService trackingAlertService) {
        this.jdbcTemplate = jdbcTemplate;
        this.trackingAlertService = trackingAlertService;
    }

    @Scheduled(fixedDelayString = "${ventourkids.tracking.gps-watch-ms:30000}")
    public void scanInProgressTours() {
        try {
            List<GuideFixRow> rows = jdbcTemplate.query(
                    """
                    SELECT ov.operation_plan_id,
                           ov.tour_guide_profile_id,
                           MAX(a.full_name) AS guide_name,
                           MAX(COALESCE(
                               NULLIF(btrim(ov.plate_number), ''),
                               NULLIF(btrim(ov.external_label), ''),
                               NULLIF(btrim(ov.vehicle_type), ''),
                               'Xe'
                           )) AS vehicle_label,
                           MAX(te.recorded_at) AS last_fix_at,
                           op.updated_at AS plan_updated_at
                    FROM operation_vehicles ov
                    JOIN operation_plans op ON op.id = ov.operation_plan_id
                    LEFT JOIN user_profiles up ON up.id = ov.tour_guide_profile_id
                    LEFT JOIN accounts a ON a.id = up.account_id
                    LEFT JOIN telemetry_events te
                      ON te.operation_plan_id = ov.operation_plan_id
                     AND te.tour_guide_id = ov.tour_guide_profile_id
                     AND te.event_type = 'POSITION'
                     AND te.latitude IS NOT NULL
                    WHERE op.status = 'IN_PROGRESS'
                      AND ov.tour_guide_profile_id IS NOT NULL
                    GROUP BY ov.operation_plan_id, ov.tour_guide_profile_id, op.updated_at
                    """,
                    (rs, rowNum) -> new GuideFixRow(
                            rs.getObject("operation_plan_id", UUID.class),
                            rs.getObject("tour_guide_profile_id", UUID.class),
                            rs.getString("guide_name"),
                            rs.getString("vehicle_label"),
                            toInstant(rs.getTimestamp("last_fix_at")),
                            toInstant(rs.getTimestamp("plan_updated_at"))));
            Instant now = Instant.now();
            for (GuideFixRow row : rows) {
                apply(row, now);
            }
        } catch (RuntimeException exception) {
            log.warn("GPS signal watch scan failed", exception);
        }
    }

    void apply(GuideFixRow row, Instant now) {
        String guideName = displayGuideName(row.guideName());
        String vehicleLabel = displayVehicleLabel(row.vehicleLabel());
        boolean live = row.lastFixAt() != null
                && Duration.between(row.lastFixAt(), now).compareTo(SIGNAL_WINDOW) <= 0;
        if (live) {
            trackingAlertService.resolveOpen(
                    row.planId(),
                    row.guideId(),
                    TrackingAlertService.TYPE_GPS_SIGNAL_LOST,
                    resolveNote(guideName, vehicleLabel));
            return;
        }
        if (row.lastFixAt() == null
                && row.planUpdatedAt() != null
                && Duration.between(row.planUpdatedAt(), now).compareTo(STARTUP_GRACE) < 0) {
            return;
        }
        trackingAlertService.raiseOrRefresh(
                row.planId(),
                row.guideId(),
                TrackingAlertService.TYPE_GPS_SIGNAL_LOST,
                "WARNING",
                lostTitle(guideName, vehicleLabel),
                row.lastFixAt() == null
                        ? neverFixedMessage(guideName, vehicleLabel)
                        : staleMessage(guideName, vehicleLabel));
    }

    static String displayGuideName(String guideName) {
        return StringUtils.hasText(guideName) ? guideName.trim() : "HDV";
    }

    static String displayVehicleLabel(String vehicleLabel) {
        return StringUtils.hasText(vehicleLabel) ? vehicleLabel.trim() : "Xe";
    }

    static String displayVehicleLabel(String plateNumber, String externalLabel, String vehicleType) {
        if (StringUtils.hasText(plateNumber)) {
            return plateNumber.trim();
        }
        if (StringUtils.hasText(externalLabel)) {
            return externalLabel.trim();
        }
        if (StringUtils.hasText(vehicleType)) {
            return vehicleType.trim();
        }
        return "Xe";
    }

    static String lostTitle(String guideName, String vehicleLabel) {
        if ("HDV".equals(guideName)) {
            return "Mất tín hiệu GPS — HDV · " + vehicleLabel;
        }
        return "Mất tín hiệu GPS — HDV " + guideName + " · " + vehicleLabel;
    }

    static String neverFixedMessage(String guideName, String vehicleLabel) {
        return "Chuyến đang chạy nhưng điện thoại HDV " + guideName + " (" + vehicleLabel + ") chưa gửi vị trí.";
    }

    static String staleMessage(String guideName, String vehicleLabel) {
        return "Không nhận vị trí mới từ điện thoại HDV " + guideName + " (" + vehicleLabel + ") trong hơn 90 giây.";
    }

    static String resolveNote(String guideName, String vehicleLabel) {
        return "Tín hiệu GPS điện thoại HDV " + guideName + " (" + vehicleLabel + ") đã trở lại";
    }

    static String gapOverrideTitle(String guideName, String vehicleLabel) {
        return "HDV " + guideName + " (" + vehicleLabel + ") thao tác khi chưa có vị trí GPS";
    }

    static String gapOverrideMessage(String guideName, String vehicleLabel, String action, String reason) {
        return "HDV " + guideName + " (" + vehicleLabel + ") đang " + action
                + " khi GPS bật nhưng chưa lock được vị trí. Lý do: " + reason;
    }

    private static Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    record GuideFixRow(
            UUID planId,
            UUID guideId,
            String guideName,
            String vehicleLabel,
            Instant lastFixAt,
            Instant planUpdatedAt) {
    }
}
