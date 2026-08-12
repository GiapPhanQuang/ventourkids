package com.ventourkids.management.operationplan.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.management.operationplan.dto.TourGuideAvailabilityResponse;
import com.ventourkids.management.operationplan.dto.TourGuideAvailabilityResponse.Conflict;
import com.ventourkids.management.operationplan.entity.OperationCheckpoint;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.repository.OperationCheckpointRepository;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.tourguide.dto.TourGuideResponse;
import com.ventourkids.management.tourguide.entity.TourGuideStatus;
import com.ventourkids.management.tourguide.service.TourGuideService;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

/**
 * Surfaces whether registry tour guides are already on other operation plans
 * (especially overlapping windows or IN_PROGRESS) when Ops searches to assign them.
 */
@Service
public class TourGuideAvailabilityService {

    private static final Set<OperationPlanStatus> OPEN_STATUSES = EnumSet.of(
            OperationPlanStatus.PENDING_PLANNING,
            OperationPlanStatus.PLANNING,
            OperationPlanStatus.IN_REVIEW,
            OperationPlanStatus.APPROVED,
            OperationPlanStatus.READY,
            OperationPlanStatus.IN_PROGRESS);

    private final OperationPlanRepository planRepository;
    private final OperationCheckpointRepository checkpointRepository;
    private final TourGuideService tourGuideService;
    private final JdbcTemplate jdbcTemplate;

    public TourGuideAvailabilityService(
            OperationPlanRepository planRepository,
            OperationCheckpointRepository checkpointRepository,
            TourGuideService tourGuideService,
            JdbcTemplate jdbcTemplate) {
        this.planRepository = planRepository;
        this.checkpointRepository = checkpointRepository;
        this.tourGuideService = tourGuideService;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(readOnly = true)
    public List<TourGuideAvailabilityResponse> searchForPlan(UUID planId, String keyword) {
        return searchForPlan(planId, keyword, "SEARCH");
    }

    @Transactional(readOnly = true)
    public List<TourGuideAvailabilityResponse> searchForPlan(UUID planId, String keyword, String intent) {
        boolean placeIntent = "PLACE".equalsIgnoreCase(intent);
        OperationPlan plan = planRepository.findById(planId)
                .orElseThrow(() -> new AppException("OPPLAN_NOT_FOUND",
                        "Operation plan not found", HttpStatus.NOT_FOUND));
        Window candidateWindow = findWindow(planId).orElse(null);

        List<TourGuideResponse> guides = tourGuideService.findAll(TourGuideStatus.ACTIVE, keyword);
        if (guides.isEmpty()) {
            return List.of();
        }

        List<UUID> guideIds = guides.stream().map(TourGuideResponse::id).toList();
        Map<UUID, List<ConflictRow>> conflictsByGuide = loadConflicts(planId, guideIds);

        List<TourGuideAvailabilityResponse> result = new ArrayList<>(guides.size());
        for (TourGuideResponse guide : guides) {
            result.add(toAvailabilityResponse(
                    guide, conflictsByGuide.getOrDefault(guide.id(), List.of()), candidateWindow, placeIntent));
        }
        return result;
    }

    /**
     * Availability for specific guide profile ids already on a plan (board snapshot).
     */
    @Transactional(readOnly = true)
    public Map<UUID, TourGuideAvailabilityResponse> availabilityForGuideIds(
            UUID planId, List<UUID> guideIds, String intent) {
        if (guideIds == null || guideIds.isEmpty()) {
            return Map.of();
        }
        boolean placeIntent = "PLACE".equalsIgnoreCase(intent);
        Window candidateWindow = findWindow(planId).orElse(null);
        Map<UUID, List<ConflictRow>> conflictsByGuide = loadConflicts(planId, guideIds);
        Map<UUID, TourGuideAvailabilityResponse> result = new HashMap<>();
        for (UUID guideId : guideIds) {
            try {
                TourGuideResponse guide = tourGuideService.findById(guideId);
                if (guide.status() != TourGuideStatus.ACTIVE) {
                    continue;
                }
                result.put(guideId, toAvailabilityResponse(
                        guide, conflictsByGuide.getOrDefault(guideId, List.of()), candidateWindow, placeIntent));
            } catch (AppException ex) {
                // Skip missing/inactive profiles on the board snapshot.
            }
        }
        return result;
    }

    private TourGuideAvailabilityResponse toAvailabilityResponse(
            TourGuideResponse guide,
            List<ConflictRow> rows,
            Window candidateWindow,
            boolean placeIntent) {
        List<Conflict> conflicts = new ArrayList<>();
        boolean assigned = false;
        boolean overlap = false;
        boolean inProgress = false;

        for (ConflictRow row : rows) {
            boolean rowInProgress = row.status() == OperationPlanStatus.IN_PROGRESS;
            boolean rowOverlap = candidateWindow != null
                    && row.windowStart() != null
                    && row.windowEnd() != null
                    && overlaps(candidateWindow, new Window(row.windowStart(), row.windowEnd()));
            assigned = true;
            inProgress = inProgress || rowInProgress;
            overlap = overlap || rowOverlap;
            conflicts.add(new Conflict(
                    row.planId(),
                    row.plannedDate(),
                    row.status(),
                    row.windowStart(),
                    row.windowEnd(),
                    rowInProgress,
                    rowOverlap,
                    row.source()));
        }

        String availabilityStatus;
        if (inProgress) {
            availabilityStatus = "IN_PROGRESS";
        } else if (overlap) {
            availabilityStatus = "TIME_OVERLAP";
        } else if (assigned) {
            availabilityStatus = "ASSIGNED";
        } else {
            availabilityStatus = "AVAILABLE";
        }

        boolean placeBlocked = placeIntent
                && ("TIME_OVERLAP".equals(availabilityStatus) || "IN_PROGRESS".equals(availabilityStatus));
        String placeBlockReason = placeBlocked ? buildSummary(availabilityStatus, conflicts) : null;

        return TourGuideAvailabilityResponse.from(
                guide,
                availabilityStatus,
                "AVAILABLE".equals(availabilityStatus),
                assigned,
                overlap,
                inProgress,
                buildSummary(availabilityStatus, conflicts),
                conflicts,
                placeBlocked,
                placeBlockReason);
    }

    private String buildSummary(String status, List<Conflict> conflicts) {
        return switch (status) {
            case "IN_PROGRESS" -> {
                Conflict hit = conflicts.stream().filter(Conflict::inProgress).findFirst().orElse(null);
                yield hit == null
                        ? "Đang thực thi tour khác"
                        : "Đang thực thi tour " + shortPlanLabel(hit);
            }
            case "TIME_OVERLAP" -> {
                Conflict hit = conflicts.stream().filter(Conflict::timeOverlap).findFirst().orElse(null);
                yield hit == null
                        ? "Trùng khung giờ với tour khác"
                        : "Trùng giờ với tour " + shortPlanLabel(hit);
            }
            case "ASSIGNED" -> {
                Conflict hit = conflicts.isEmpty() ? null : conflicts.get(0);
                yield hit == null
                        ? "Đã gán tour khác"
                        : "Đã gán tour " + shortPlanLabel(hit) + " (" + hit.planStatus() + ")";
            }
            default -> "Rảnh";
        };
    }

    private static String shortPlanLabel(Conflict conflict) {
        if (conflict.plannedDate() != null) {
            return conflict.plannedDate() + " · " + conflict.operationPlanId().toString().substring(0, 8);
        }
        return conflict.operationPlanId().toString().substring(0, 8);
    }

    private Map<UUID, List<ConflictRow>> loadConflicts(UUID candidatePlanId, List<UUID> guideIds) {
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

    private java.util.Optional<Window> findWindow(UUID planId) {
        List<OperationCheckpoint> checkpoints =
                checkpointRepository.findByOperationPlanIdOrderBySortOrderAsc(planId);
        OperationCheckpoint pickup = checkpoints.stream()
                .filter(c -> "PICKUP".equalsIgnoreCase(c.getKind()))
                .filter(c -> c.getPlannedStart() != null)
                .findFirst()
                .orElse(null);
        OperationCheckpoint dropoff = checkpoints.stream()
                .filter(c -> "DROPOFF".equalsIgnoreCase(c.getKind()))
                .filter(c -> c.getPlannedStart() != null)
                .reduce((first, second) -> second)
                .orElse(null);
        if (pickup == null || dropoff == null) {
            return java.util.Optional.empty();
        }
        Instant start = pickup.getPlannedStart();
        Instant end = dropoff.getPlannedStart();
        if (!end.isAfter(start)) {
            return java.util.Optional.empty();
        }
        return java.util.Optional.of(new Window(start, end));
    }

    /** Same rule as vehicle/tracker: end == next start is hand-over, not overlap. */
    private static boolean overlaps(Window a, Window b) {
        return a.start().isBefore(b.end()) && b.start().isBefore(a.end());
    }

    private static Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    private record Window(Instant start, Instant end) {
    }

    private record ConflictRow(
            UUID guideId,
            UUID planId,
            OperationPlanStatus status,
            LocalDate plannedDate,
            Instant windowStart,
            Instant windowEnd,
            String source) {
    }
}
