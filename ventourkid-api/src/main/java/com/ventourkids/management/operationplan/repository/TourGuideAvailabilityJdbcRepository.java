package com.ventourkids.management.operationplan.repository;

import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Repository
public class TourGuideAvailabilityJdbcRepository {

    private static final Set<OperationPlanStatus> OPEN_STATUSES = EnumSet.of(
            OperationPlanStatus.PENDING_PLANNING,
            OperationPlanStatus.PLANNING,
            OperationPlanStatus.IN_REVIEW,
            OperationPlanStatus.APPROVED,
            OperationPlanStatus.READY,
            OperationPlanStatus.IN_PROGRESS);

    private final JdbcTemplate jdbcTemplate;

    public TourGuideAvailabilityJdbcRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Map<UUID, List<ConflictRow>> loadConflicts(UUID candidatePlanId, List<UUID> guideIds) {
        if (guideIds.isEmpty()) {
            return Map.of();
        }
        String placeholders = guideIds.stream().map(id -> "?").collect(Collectors.joining(","));
        List<Object> args = new ArrayList<>();
        args.add(candidatePlanId);
        args.addAll(guideIds);
        args.add(candidatePlanId);
        args.addAll(guideIds);

        String sql = """
                SELECT guide_id, plan_id, status, planned_date, window_start, window_end, source
                FROM (
                  SELECT ov.tour_guide_profile_id AS guide_id,
                         op.id AS plan_id,
                         op.status AS status,
                         op.planned_date AS planned_date,
                         (SELECT oc.planned_start FROM operation_checkpoints oc
                           WHERE oc.operation_plan_id = op.id
                             AND upper(oc.kind) = 'PICKUP'
                             AND oc.planned_start IS NOT NULL
                           ORDER BY oc.sort_order ASC
                           LIMIT 1) AS window_start,
                         (SELECT oc.planned_start FROM operation_checkpoints oc
                           WHERE oc.operation_plan_id = op.id
                             AND upper(oc.kind) = 'DROPOFF'
                             AND oc.planned_start IS NOT NULL
                           ORDER BY oc.sort_order DESC
                           LIMIT 1) AS window_end,
                         'VEHICLE_PRIMARY' AS source
                    FROM operation_vehicles ov
                    JOIN operation_plans op ON op.id = ov.operation_plan_id
                   WHERE op.id <> ?
                     AND ov.tour_guide_profile_id IN (%s)
                     AND op.status IN (%s)
                  UNION
                  SELECT bra.user_profile_id AS guide_id,
                         op.id AS plan_id,
                         op.status AS status,
                         op.planned_date AS planned_date,
                         (SELECT oc.planned_start FROM operation_checkpoints oc
                           WHERE oc.operation_plan_id = op.id
                             AND upper(oc.kind) = 'PICKUP'
                             AND oc.planned_start IS NOT NULL
                           ORDER BY oc.sort_order ASC
                           LIMIT 1) AS window_start,
                         (SELECT oc.planned_start FROM operation_checkpoints oc
                           WHERE oc.operation_plan_id = op.id
                             AND upper(oc.kind) = 'DROPOFF'
                             AND oc.planned_start IS NOT NULL
                           ORDER BY oc.sort_order DESC
                           LIMIT 1) AS window_end,
                         'ACCOMPANYING' AS source
                    FROM booking_roster_accompanying bra
                    JOIN operation_plans op ON op.id = bra.operation_plan_id
                   WHERE op.id <> ?
                     AND bra.user_profile_id IN (%s)
                     AND bra.participant_role = 'TOUR_GUIDE'
                     AND bra.roster_status = 'ACTIVE'
                     AND op.status IN (%s)
                ) conflicts
                ORDER BY guide_id, planned_date NULLS LAST, plan_id
                """.formatted(
                placeholders,
                statusInClause(),
                placeholders,
                statusInClause());

        List<ConflictRow> rawRows = jdbcTemplate.query(sql, (rs, rowNum) -> {
            UUID guideId = rs.getObject("guide_id", UUID.class);
            UUID planId = rs.getObject("plan_id", UUID.class);
            if (guideId == null || planId == null) {
                return null;
            }
            OperationPlanStatus status;
            try {
                status = OperationPlanStatus.valueOf(rs.getString("status"));
            } catch (Exception ex) {
                return null;
            }
            if (!OPEN_STATUSES.contains(status)) {
                return null;
            }
            LocalDate plannedDate = rs.getDate("planned_date") == null
                    ? null
                    : rs.getDate("planned_date").toLocalDate();
            return new ConflictRow(
                    guideId,
                    planId,
                    status,
                    plannedDate,
                    toInstant(rs.getTimestamp("window_start")),
                    toInstant(rs.getTimestamp("window_end")),
                    rs.getString("source"));
        }, args.toArray());

        Map<UUID, LinkedHashMap<UUID, ConflictRow>> byGuide = new HashMap<>();
        for (ConflictRow row : rawRows) {
            if (row == null) {
                continue;
            }
            byGuide.computeIfAbsent(row.guideId(), key -> new LinkedHashMap<>())
                    .merge(row.planId(), row, (existing, incoming) -> {
                        Instant mergedStart = existing.windowStart() != null
                                ? existing.windowStart() : incoming.windowStart();
                        Instant mergedEnd = existing.windowEnd() != null
                                ? existing.windowEnd() : incoming.windowEnd();
                        String source = "VEHICLE_PRIMARY".equals(existing.source())
                                || "VEHICLE_PRIMARY".equals(incoming.source())
                                ? "VEHICLE_PRIMARY" : existing.source();
                        return new ConflictRow(
                                existing.guideId(), existing.planId(), existing.status(),
                                existing.plannedDate() != null ? existing.plannedDate() : incoming.plannedDate(),
                                mergedStart, mergedEnd, source);
                    });
        }

        Map<UUID, List<ConflictRow>> result = new HashMap<>();
        byGuide.forEach((guideId, plans) -> result.put(guideId, new ArrayList<>(plans.values())));
        return result;
    }

    private static String statusInClause() {
        return OPEN_STATUSES.stream()
                .map(status -> "'" + status.name() + "'")
                .collect(Collectors.joining(", "));
    }

    private static Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    public record ConflictRow(
            UUID guideId,
            UUID planId,
            OperationPlanStatus status,
            LocalDate plannedDate,
            Instant windowStart,
            Instant windowEnd,
            String source) {
    }
}
