package com.ventourkids.features.attendance.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * History for one itinerary attendance box uses that plan item (and the same
 * checkpoint + leg on other vehicles). Sessions keep their stored plan item;
 * they are not moved to another stop because the clock is closer.
 */
final class AttendanceHistoryBinder {

    private AttendanceHistoryBinder() {
    }

    record ActivityRef(
            UUID planItemId,
            UUID checkpointId,
            Instant plannedStart,
            UUID operationVehicleId,
            String legType) {
    }

    record SessionRef(
            UUID sessionId,
            UUID checkpointId,
            UUID planItemId,
            UUID operationVehicleId,
            String status,
            Instant startedAt) {
    }

    static List<SessionRef> matchingSessions(
            ActivityRef target,
            List<ActivityRef> allActivities,
            List<SessionRef> sessions,
            boolean includeSameLegSiblings) {
        if (target == null || sessions == null || sessions.isEmpty()) {
            return List.of();
        }
        Set<UUID> acceptedIds = includeSameLegSiblings
                ? relatedPlanItemIds(target, allActivities)
                : Set.of(target.planItemId());
        List<ActivityRef> atCheckpoint = activitiesAtCheckpoint(allActivities, target.checkpointId());
        List<SessionRef> matched = new ArrayList<>();
        for (SessionRef session : sessions) {
            if (session.planItemId() != null) {
                if (acceptedIds.contains(session.planItemId())) {
                    matched.add(session);
                }
                continue;
            }
            if (!Objects.equals(session.checkpointId(), target.checkpointId())) {
                continue;
            }
            ActivityRef nearest = nearest(session, atCheckpoint);
            if (nearest != null && acceptedIds.contains(nearest.planItemId())) {
                matched.add(session);
            }
        }
        if (includeSameLegSiblings) {
            return matched;
        }
        return sessionsForActivity(target, matched);
    }

    static Set<UUID> relatedPlanItemIds(ActivityRef target, List<ActivityRef> allActivities) {
        Set<UUID> ids = new LinkedHashSet<>();
        ids.add(target.planItemId());
        String targetLeg = normalizeLeg(target.legType());
        if (allActivities == null) {
            return ids;
        }
        for (ActivityRef other : allActivities) {
            if (!Objects.equals(target.checkpointId(), other.checkpointId())) {
                continue;
            }
            if (!targetLeg.equals(normalizeLeg(other.legType()))) {
                continue;
            }
            ids.add(other.planItemId());
        }
        return ids;
    }

    static UUID assignActivityId(SessionRef session, List<ActivityRef> activities) {
        if (session == null || activities == null || activities.isEmpty()) {
            return null;
        }
        if (session.planItemId() != null) {
            for (ActivityRef activity : activities) {
                if (session.planItemId().equals(activity.planItemId())) {
                    return activity.planItemId();
                }
            }
        }
        List<ActivityRef> atCheckpoint = activitiesAtCheckpoint(activities, session.checkpointId());
        ActivityRef nearest = nearest(session, atCheckpoint.isEmpty() ? activities : atCheckpoint);
        return nearest == null ? null : nearest.planItemId();
    }

    static Map<UUID, List<SessionRef>> groupByActivity(
            List<ActivityRef> activities,
            List<SessionRef> sessions) {
        Map<UUID, List<SessionRef>> grouped = new LinkedHashMap<>();
        for (ActivityRef activity : activities) {
            grouped.putIfAbsent(activity.planItemId(), new ArrayList<>());
        }
        for (SessionRef session : sessions) {
            UUID activityId = assignActivityId(session, activities);
            if (activityId == null) {
                continue;
            }
            grouped.computeIfAbsent(activityId, ignored -> new ArrayList<>()).add(session);
        }
        return grouped;
    }

    static List<SessionRef> sessionsForActivity(ActivityRef activity, List<SessionRef> sessions) {
        List<SessionRef> scoped = new ArrayList<>();
        for (SessionRef session : sessions) {
            if (activity.operationVehicleId() != null
                    && session.operationVehicleId() != null
                    && !activity.operationVehicleId().equals(session.operationVehicleId())) {
                continue;
            }
            scoped.add(session);
        }
        return scoped;
    }

    /**
     * Newest session updates the row, but PRESENT from any staff session of
     * this activity wins over ABSENT.
     */
    static boolean preferRecord(
            String candidateStatus,
            Instant candidateTime,
            String existingStatus,
            Instant existingTime) {
        int candidateRank = statusRank(candidateStatus);
        int existingRank = statusRank(existingStatus);
        if (candidateRank != existingRank) {
            return candidateRank > existingRank;
        }
        Instant candidateAt = candidateTime == null ? Instant.EPOCH : candidateTime;
        Instant existingAt = existingTime == null ? Instant.EPOCH : existingTime;
        return candidateAt.isAfter(existingAt);
    }

    static int statusRank(String status) {
        if (status == null || status.isBlank()) {
            return 1;
        }
        return switch (status.trim().toUpperCase()) {
            case "PRESENT" -> 3;
            case "ABSENT", "LATE" -> 2;
            default -> 1;
        };
    }

    static String normalizeLeg(String legType) {
        if (legType == null || legType.isBlank()) {
            return "BOARDING";
        }
        return legType.trim().toUpperCase();
    }

    private static List<ActivityRef> activitiesAtCheckpoint(List<ActivityRef> activities, UUID checkpointId) {
        if (activities == null || checkpointId == null) {
            return List.of();
        }
        List<ActivityRef> matches = new ArrayList<>();
        for (ActivityRef activity : activities) {
            if (checkpointId.equals(activity.checkpointId())) {
                matches.add(activity);
            }
        }
        return matches;
    }

    private static ActivityRef nearest(SessionRef session, List<ActivityRef> activities) {
        ActivityRef best = null;
        long bestDelta = Long.MAX_VALUE;
        for (ActivityRef activity : activities) {
            long currentDelta = delta(session.startedAt(), activity.plannedStart());
            if (best == null || currentDelta < bestDelta) {
                best = activity;
                bestDelta = currentDelta;
            }
        }
        return best;
    }

    private static long delta(Instant startedAt, Instant plannedStart) {
        if (startedAt == null || plannedStart == null) {
            return Long.MAX_VALUE;
        }
        return Math.abs(startedAt.toEpochMilli() - plannedStart.toEpochMilli());
    }
}
