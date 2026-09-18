package com.ventourkids.management.operationplan.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.management.operationplan.dto.TourGuideAvailabilityResponse;
import com.ventourkids.management.operationplan.dto.TourGuideAvailabilityResponse.Conflict;
import com.ventourkids.management.operationplan.entity.OperationCheckpoint;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.repository.OperationCheckpointRepository;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.repository.TourGuideAvailabilityJdbcRepository;
import com.ventourkids.management.operationplan.repository.TourGuideAvailabilityJdbcRepository.ConflictRow;
import com.ventourkids.management.tourguide.dto.TourGuideResponse;
import com.ventourkids.management.tourguide.entity.TourGuideStatus;
import com.ventourkids.management.tourguide.service.TourGuideService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class TourGuideAvailabilityService {

    private final OperationPlanRepository planRepository;
    private final OperationCheckpointRepository checkpointRepository;
    private final TourGuideService tourGuideService;
    private final TourGuideAvailabilityJdbcRepository availabilityRepository;

    public TourGuideAvailabilityService(
            OperationPlanRepository planRepository,
            OperationCheckpointRepository checkpointRepository,
            TourGuideService tourGuideService,
            TourGuideAvailabilityJdbcRepository availabilityRepository) {
        this.planRepository = planRepository;
        this.checkpointRepository = checkpointRepository;
        this.tourGuideService = tourGuideService;
        this.availabilityRepository = availabilityRepository;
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
        Map<UUID, List<ConflictRow>> conflictsByGuide = availabilityRepository.loadConflicts(planId, guideIds);

        List<TourGuideAvailabilityResponse> result = new ArrayList<>(guides.size());
        for (TourGuideResponse guide : guides) {
            result.add(toAvailabilityResponse(
                    guide, conflictsByGuide.getOrDefault(guide.id(), List.of()), candidateWindow, placeIntent));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public Map<UUID, TourGuideAvailabilityResponse> availabilityForGuideIds(
            UUID planId, List<UUID> guideIds, String intent) {
        if (guideIds == null || guideIds.isEmpty()) {
            return Map.of();
        }
        boolean placeIntent = "PLACE".equalsIgnoreCase(intent);
        Window candidateWindow = findWindow(planId).orElse(null);
        Map<UUID, List<ConflictRow>> conflictsByGuide = availabilityRepository.loadConflicts(planId, guideIds);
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

    private static boolean overlaps(Window a, Window b) {
        return a.start().isBefore(b.end()) && b.start().isBefore(a.end());
    }

    private record Window(Instant start, Instant end) {
    }
}
