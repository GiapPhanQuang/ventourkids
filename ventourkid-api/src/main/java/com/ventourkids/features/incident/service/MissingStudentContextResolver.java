package com.ventourkids.features.incident.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.roster.service.RosterStudentNameResolver;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.Duration;
import java.sql.Timestamp;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Collections;
import java.util.Map;
import java.util.UUID;

/** Builds an immutable operational search snapshot. Vehicle coordinates are never labelled as student coordinates. */
@Service
public class MissingStudentContextResolver {
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;
    private final RosterStudentNameResolver rosterStudentNameResolver;

    public MissingStudentContextResolver(
            JdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper,
            RosterStudentNameResolver rosterStudentNameResolver) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
        this.rosterStudentNameResolver = rosterStudentNameResolver;
    }

    public Map<String, Object> resolve(UUID operationPlanId, UUID rosterStudentId) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("snapshotVersion", 1);
        context.put("capturedAt", Instant.now().toString());
        context.put("operationPlanId", operationPlanId);
        context.put("rosterStudentId", rosterStudentId);
        String studentDisplayName = rosterStudentNameResolver
                .resolveByRosterStudentIds(List.of(rosterStudentId))
                .get(rosterStudentId);
        if (studentDisplayName != null && !studentDisplayName.isBlank()) {
            context.put("studentDisplayName", studentDisplayName);
        }
        Map<String, Object> vehicle = loadVehicle(operationPlanId, rosterStudentId);
        context.put("vehicleAssignment", vehicle);
        UUID vehicleId = vehicle.get("operationVehicleId") instanceof UUID id ? id : null;
        context.put("lastAttendance", loadLastAttendance(operationPlanId, rosterStudentId));
        context.put("checkpoints", loadCheckpoints(operationPlanId));
        context.put("vehicleLocation", loadVehicleLocation(operationPlanId, vehicleId));
        Map<String, Object> studentTracker = loadStudentTrackerLocation(operationPlanId, rosterStudentId);
        context.put("studentTrackerLocation", studentTracker);
        context.put("personalTrackerTrail", loadPersonalTrackerTrail(studentTracker, capturedAt(context)));
        context.put("companions", vehicleId == null ? List.of() : loadCompanions(operationPlanId, vehicleId, rosterStudentId));
        return context;
    }

    private Map<String, Object> loadVehicle(UUID planId, UUID studentId) {
        return jdbcTemplate.query("""
                SELECT ovr.operation_vehicle_id, COALESCE(ov.external_label, ov.plate_number, 'Vehicle') AS label
                FROM operation_vehicle_rosters ovr JOIN operation_vehicles ov ON ov.id = ovr.operation_vehicle_id
                WHERE ovr.operation_plan_id = ? AND ovr.roster_student_id = ? AND ovr.active = true
                ORDER BY ovr.assigned_at DESC LIMIT 1
                """, rs -> rs.next() ? mapOf("status", "FOUND", "operationVehicleId", rs.getObject(1, UUID.class), "label", rs.getString(2))
                : mapOf("status", "NOT_AVAILABLE"), planId, studentId);
    }

    private Map<String, Object> loadLastAttendance(UUID planId, UUID studentId) {
        return jdbcTemplate.query("""
                SELECT s.id, s.closed_at, s.operation_vehicle_id, c.id, c.name, ar.final_status
                FROM attendance_records ar JOIN attendance_sessions s ON s.id = ar.session_id
                LEFT JOIN operation_checkpoints c ON c.id = s.operation_checkpoint_id
                WHERE s.tour_id = ? AND ar.student_id = ? AND s.status = 'CLOSED'
                ORDER BY s.closed_at DESC NULLS LAST, s.started_at DESC LIMIT 1
                """, rs -> rs.next() ? mapOf("status", "FOUND", "sessionId", rs.getObject(1, UUID.class),
                "closedAt", rs.getTimestamp(2) == null ? null : rs.getTimestamp(2).toInstant(),
                "operationVehicleId", rs.getObject(3, UUID.class), "checkpointId", rs.getObject(4, UUID.class),
                "checkpointName", rs.getString(5), "attendanceStatus", rs.getString(6))
                : mapOf("status", "NOT_AVAILABLE"), planId, studentId);
    }

    private Map<String, Object> loadCheckpoints(UUID planId) {
        List<Map<String, Object>> checkpoints = jdbcTemplate.queryForList("""
                SELECT id, name, kind, sort_order, planned_start, latitude, longitude
                FROM operation_checkpoints
                WHERE operation_plan_id = ? ORDER BY sort_order
                """, planId);
        return mapOf("status", checkpoints.isEmpty() ? "NOT_AVAILABLE" : "FOUND", "itinerary", checkpoints);
    }

    private Map<String, Object> loadVehicleLocation(UUID planId, UUID vehicleId) {
        if (vehicleId == null) return mapOf("status", "NOT_AVAILABLE", "locationType", "VEHICLE");
        List<String> locations = jdbcTemplate.query("""
                SELECT last_location::text FROM tracker_assignments
                WHERE operation_plan_id = ? AND operation_vehicle_id = ? AND active = true
                ORDER BY updated_at DESC LIMIT 1
                """, (rs, row) -> rs.getString(1), planId, vehicleId);
        return location(locations, "VEHICLE");
    }

    private Map<String, Object> loadStudentTrackerLocation(UUID planId, UUID studentId) {
        return jdbcTemplate.query("""
                SELECT id, last_location::text FROM tracker_assignments
                WHERE operation_plan_id = ? AND roster_student_id = ? AND active = true
                ORDER BY updated_at DESC LIMIT 1
                """, rs -> {
            if (!rs.next()) return mapOf("status", "NOT_AVAILABLE", "locationType", "STUDENT_DEVICE");
            Map<String, Object> result = location(Collections.singletonList(rs.getString(2)), "STUDENT_DEVICE");
            result.put("assignmentId", rs.getObject(1, UUID.class));
            return result;
        }, planId, studentId);
    }

    /**
     * Keeps the last hour of personal-device reports in the exact order the
     * server received them. The order is intentionally not inferred from GPS
     * timestamps because a device can upload buffered positions later.
     */
    private Map<String, Object> loadPersonalTrackerTrail(Map<String, Object> tracker, Instant capturedAt) {
        UUID assignmentId = tracker.get("assignmentId") instanceof UUID id ? id : null;
        if (assignmentId == null) return mapOf("status", "NOT_AVAILABLE", "locationType", "STUDENT_DEVICE", "points", List.of());
        Instant from = capturedAt.minus(Duration.ofMinutes(60));
        List<Map<String, Object>> points = jdbcTemplate.query("""
                SELECT COALESCE(filtered_latitude, latitude), COALESCE(filtered_longitude, longitude), recorded_at, received_at
                FROM telemetry_events
                WHERE assignment_id = ? AND received_at >= ? AND received_at <= ?
                  AND COALESCE(filtered_latitude, latitude) IS NOT NULL
                  AND COALESCE(filtered_longitude, longitude) IS NOT NULL
                ORDER BY received_at ASC, recorded_at ASC LIMIT 720
                """, (rs, row) -> {
                    Timestamp recordedAt = rs.getTimestamp(3);
                    Timestamp receivedAt = rs.getTimestamp(4);
                    return mapOf("latitude", rs.getBigDecimal(1), "longitude", rs.getBigDecimal(2),
                            "recordedAt", recordedAt == null ? null : recordedAt.toInstant(),
                            "receivedAt", receivedAt == null ? null : receivedAt.toInstant());
                },
                assignmentId, Timestamp.from(from), Timestamp.from(capturedAt));
        return mapOf("status", points.isEmpty() ? "NOT_AVAILABLE" : "FOUND", "locationType", "STUDENT_DEVICE",
                "windowMinutes", 60, "points", points);
    }

    private Instant capturedAt(Map<String, Object> context) {
        return Instant.parse((String) context.get("capturedAt"));
    }

    private Map<String, Object> location(List<String> locations, String type) {
        if (locations.isEmpty() || locations.get(0) == null) return mapOf("status", "NOT_AVAILABLE", "locationType", type);
        try { return mapOf("status", "FOUND", "locationType", type, "lastLocation", objectMapper.readValue(locations.get(0), Object.class)); }
        catch (Exception ignored) { return mapOf("status", "FOUND", "locationType", type, "lastLocationRaw", locations.get(0)); }
    }

    private List<Map<String, Object>> loadCompanions(UUID planId, UUID vehicleId, UUID missingStudentId) {
        return jdbcTemplate.queryForList("""
                SELECT ovr.roster_student_id, COALESCE(brs.full_name_masked, 'Student') AS display_name
                FROM operation_vehicle_rosters ovr JOIN booking_roster_students brs ON brs.id = ovr.roster_student_id
                WHERE ovr.operation_plan_id = ? AND ovr.operation_vehicle_id = ? AND ovr.active = true
                  AND ovr.roster_student_id <> ? AND brs.roster_status = 'ACTIVE'
                ORDER BY brs.full_name_masked
                """, planId, vehicleId, missingStudentId);
    }

    public List<Map<String, Object>> listCandidates(UUID planId) {
        List<Map<String, Object>> candidates = jdbcTemplate.queryForList("""
                SELECT brs.id AS roster_student_id, COALESCE(brs.full_name_masked, 'Student') AS display_name,
                       COALESCE(ov.external_label, ov.plate_number, 'Unassigned') AS vehicle_label
                FROM booking_roster_students brs
                LEFT JOIN operation_vehicle_rosters ovr ON ovr.roster_student_id = brs.id
                    AND ovr.operation_plan_id = ? AND ovr.active = true
                LEFT JOIN operation_vehicles ov ON ov.id = ovr.operation_vehicle_id
                WHERE brs.roster_status = 'ACTIVE'
                  AND EXISTS (SELECT 1 FROM operation_vehicle_rosters assigned
                              WHERE assigned.operation_plan_id = ? AND assigned.roster_student_id = brs.id
                                AND assigned.active = true)
                ORDER BY brs.full_name_masked
                """, planId, planId);
        Map<UUID, String> fullNames = rosterStudentNameResolver.resolveByRosterStudentIds(
                candidates.stream()
                        .map(row -> row.get("roster_student_id"))
                        .filter(UUID.class::isInstance)
                        .map(UUID.class::cast)
                        .toList());
        return candidates.stream()
                .map(row -> {
                    Map<String, Object> result = new LinkedHashMap<>(row);
                    Object id = row.get("roster_student_id");
                    if (id instanceof UUID rosterStudentId && fullNames.containsKey(rosterStudentId)) {
                        result.put("display_name", fullNames.get(rosterStudentId));
                    }
                    return result;
                })
                .toList();
    }

    private Map<String, Object> mapOf(Object... values) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) map.put((String) values[i], values[i + 1]);
        return map;
    }
}
