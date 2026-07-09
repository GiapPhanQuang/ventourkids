package com.ventourkids.features.attendance.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.attendance.dto.AttendanceRecordResponse;
import com.ventourkids.features.attendance.dto.AttendanceSessionResultsResponse;
import com.ventourkids.features.attendance.dto.CloseAttendanceSessionResponse;
import com.ventourkids.features.attendance.dto.OfflineSyncRequest;
import com.ventourkids.features.attendance.dto.OfflineSyncResponse;
import com.ventourkids.features.attendance.dto.OverrideAttendanceRecordRequest;
import com.ventourkids.features.attendance.dto.StartAttendanceSessionRequest;
import com.ventourkids.features.attendance.dto.StartAttendanceSessionResponse;
import com.ventourkids.integration.kafka.KafkaEventPublisher;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class AttendanceSessionService {
    private static final List<String> VALID_FINAL_STATUSES = List.of("PENDING", "PRESENT", "ABSENT", "LATE");

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;
    private final KafkaEventPublisher kafkaEventPublisher;

    public AttendanceSessionService(
            JdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper,
            KafkaEventPublisher kafkaEventPublisher) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
        this.kafkaEventPublisher = kafkaEventPublisher;
    }

    @Transactional
    public StartAttendanceSessionResponse startSession(UUID actorId, StartAttendanceSessionRequest request) {
        UUID sessionId = UUID.randomUUID();
        List<StudentRosterItem> students = loadRoster(request.tourId(), request.groupIds());
        UUID schoolId = students.isEmpty() ? null : students.get(0).schoolId();
        String sessionType = normalizeSessionType(request.sessionType());

        jdbcTemplate.update("""
                INSERT INTO attendance_sessions
                    (id, tour_id, school_id, checkpoint_id, session_type, status, started_by, started_at, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, 'OPEN', ?, now(), now(), now())
                """,
                sessionId,
                request.tourId(),
                schoolId,
                request.checkpointId(),
                sessionType,
                actorId);

        for (StudentRosterItem student : students) {
            jdbcTemplate.update("""
                    INSERT INTO attendance_records
                        (id, session_id, student_id, final_status, method, created_at, updated_at)
                    VALUES (?, ?, ?, 'PENDING', 'MANUAL_REQUIRED', now(), now())
                    ON CONFLICT (session_id, student_id) DO NOTHING
                    """,
                    UUID.randomUUID(),
                    sessionId,
                    student.studentId());
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sessionId", sessionId);
        payload.put("tourId", request.tourId());
        payload.put("checkpointId", request.checkpointId());
        payload.put("schoolId", schoolId);
        payload.put("studentCount", students.size());
        kafkaEventPublisher.publishAttendanceEvent("ATTENDANCE_SESSION_STARTED", payload);
        writeAudit(sessionId, null, actorId, "SESSION_STARTED", null, payload);

        return new StartAttendanceSessionResponse(sessionId, request.checkpointId(), "OPEN", students.size());
    }

    @Transactional(readOnly = true)
    public AttendanceSessionResultsResponse getResults(UUID sessionId) {
        String status = sessionStatus(sessionId);
        List<AttendanceSessionResultsResponse.RecordItem> records = jdbcTemplate.query("""
                SELECT r.student_id, s.full_name, r.final_status, r.method, r.confidence
                FROM attendance_records r
                JOIN students s ON s.id = r.student_id
                WHERE r.session_id = ?
                ORDER BY s.full_name ASC
                """,
                (rs, rowNum) -> new AttendanceSessionResultsResponse.RecordItem(
                        rs.getObject("student_id", UUID.class),
                        rs.getString("full_name"),
                        rs.getString("final_status"),
                        rs.getString("method"),
                        rs.getBigDecimal("confidence")),
                sessionId);

        return new AttendanceSessionResultsResponse(sessionId, status, summarize(sessionId), records);
    }

    @Transactional
    public AttendanceRecordResponse overrideRecord(
            UUID actorId,
            UUID sessionId,
            UUID studentId,
            OverrideAttendanceRecordRequest request) {
        assertSessionOpen(sessionId);
        String finalStatus = normalizeFinalStatus(request.finalStatus());
        if (!StringUtils.hasText(request.reason())) {
            throw new AppException("ATT-004", "Override reason is required", HttpStatus.BAD_REQUEST);
        }
        ensureStudentExists(studentId);

        jdbcTemplate.update("""
                INSERT INTO attendance_records
                    (id, session_id, student_id, final_status, method, override_reason, overridden_by, overridden_at, recorded_at, created_at, updated_at)
                VALUES (?, ?, ?, ?, 'MANUAL_OVERRIDE', ?, ?, now(), now(), now(), now())
                ON CONFLICT (session_id, student_id) DO UPDATE SET
                    final_status = EXCLUDED.final_status,
                    method = 'MANUAL_OVERRIDE',
                    override_reason = EXCLUDED.override_reason,
                    overridden_by = EXCLUDED.overridden_by,
                    overridden_at = now(),
                    recorded_at = now(),
                    updated_at = now()
                """,
                UUID.randomUUID(),
                sessionId,
                studentId,
                finalStatus,
                request.reason().trim(),
                actorId);

        Map<String, Object> payload = Map.of(
                "sessionId", sessionId,
                "studentId", studentId,
                "finalStatus", finalStatus,
                "reason", request.reason().trim(),
                "actorId", actorId);
        writeAudit(sessionId, studentId, actorId, "RECORD_OVERRIDDEN", request.reason().trim(), payload);
        kafkaEventPublisher.publishAttendanceEvent("RECORD_OVERRIDDEN", payload);

        return loadRecord(sessionId, studentId);
    }

    @Transactional
    public CloseAttendanceSessionResponse closeSession(UUID actorId, UUID sessionId) {
        assertSessionOpen(sessionId);
        Integer pending = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM attendance_records WHERE session_id = ? AND final_status = 'PENDING'",
                Integer.class,
                sessionId);
        if (pending != null && pending > 0) {
            throw new AppException("ATT-005", "Attendance session still has pending records", HttpStatus.CONFLICT);
        }

        Map<String, Integer> summary = summarize(sessionId);
        Instant closedAt = Instant.now();
        jdbcTemplate.update("""
                UPDATE attendance_sessions
                SET status = 'CLOSED', closed_by = ?, closed_at = ?, summary = ?::jsonb, updated_at = now()
                WHERE id = ?
                """,
                actorId,
                Timestamp.from(closedAt),
                toJson(summary),
                sessionId);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("eventType", "ATTENDANCE_SESSION_CLOSED");
        payload.put("sessionId", sessionId);
        payload.put("closedAt", closedAt);
        payload.put("closedBy", actorId);
        payload.put("summary", summary);
        kafkaEventPublisher.publishAttendanceEvent("ATTENDANCE_SESSION_CLOSED", payload);
        writeAudit(sessionId, null, actorId, "SESSION_CLOSED", null, payload);

        return new CloseAttendanceSessionResponse(sessionId, "CLOSED", closedAt, summary);
    }

    @Transactional
    public OfflineSyncResponse syncOffline(UUID actorId, OfflineSyncRequest request) {
        int synced = 0;
        int conflicts = 0;
        List<OfflineSyncResponse.RecordResult> results = new ArrayList<>();

        for (OfflineSyncRequest.RecordItem item : request.records()) {
            String status = sessionStatus(item.attendanceSessionId());
            if ("CLOSED".equals(status)) {
                conflicts++;
                results.add(new OfflineSyncResponse.RecordResult(
                        item.attendanceSessionId(),
                        item.studentId(),
                        "CONFLICT_SESSION_CLOSED"));
                writeAudit(item.attendanceSessionId(), item.studentId(), actorId, "OFFLINE_SYNC_CONFLICT", item.reason(), Map.of(
                        "studentId", item.studentId(),
                        "recordedAt", item.recordedAt()));
                continue;
            }

            OverrideAttendanceRecordRequest overrideRequest = new OverrideAttendanceRecordRequest(
                    item.finalStatus(),
                    StringUtils.hasText(item.reason()) ? item.reason() : "Offline field sync");
            overrideRecord(actorId, item.attendanceSessionId(), item.studentId(), overrideRequest);
            synced++;
            results.add(new OfflineSyncResponse.RecordResult(
                    item.attendanceSessionId(),
                    item.studentId(),
                    "SYNCED"));
        }

        return new OfflineSyncResponse(synced, conflicts, results);
    }

    private List<StudentRosterItem> loadRoster(UUID tourId, List<UUID> groupIds) {
        if (groupIds != null && !groupIds.isEmpty()) {
            String placeholders = String.join(",", groupIds.stream().map(id -> "?").toList());
            List<Object> params = new ArrayList<>();
            params.add(tourId);
            params.addAll(groupIds);
            return jdbcTemplate.query("""
                    SELECT DISTINCT s.id AS student_id, s.school_id
                    FROM booking_roster_students brs
                    JOIN students s ON s.id = brs.student_id
                    WHERE brs.booking_id = ?
                      AND brs.class_id IN (%s)
                    ORDER BY s.id
                    """.formatted(placeholders),
                    (rs, rowNum) -> new StudentRosterItem(
                            rs.getObject("student_id", UUID.class),
                            rs.getObject("school_id", UUID.class)),
                    params.toArray());
        }

        return jdbcTemplate.query("""
                SELECT DISTINCT s.id AS student_id, s.school_id
                FROM booking_roster_students brs
                JOIN students s ON s.id = brs.student_id
                WHERE brs.booking_id = ?
                ORDER BY s.id
                """,
                (rs, rowNum) -> new StudentRosterItem(
                        rs.getObject("student_id", UUID.class),
                        rs.getObject("school_id", UUID.class)),
                tourId);
    }

    private AttendanceRecordResponse loadRecord(UUID sessionId, UUID studentId) {
        return jdbcTemplate.queryForObject("""
                SELECT session_id, student_id, final_status, method, confidence, override_reason, recorded_at
                FROM attendance_records
                WHERE session_id = ? AND student_id = ?
                """,
                (rs, rowNum) -> new AttendanceRecordResponse(
                        rs.getObject("session_id", UUID.class),
                        rs.getObject("student_id", UUID.class),
                        rs.getString("final_status"),
                        rs.getString("method"),
                        rs.getBigDecimal("confidence"),
                        rs.getString("override_reason"),
                        rs.getTimestamp("recorded_at") == null ? null : rs.getTimestamp("recorded_at").toInstant()),
                sessionId,
                studentId);
    }

    private Map<String, Integer> summarize(UUID sessionId) {
        Map<String, Integer> summary = new LinkedHashMap<>();
        summary.put("total", 0);
        summary.put("present", 0);
        summary.put("absent", 0);
        summary.put("late", 0);
        summary.put("pending", 0);
        summary.put("overridden", 0);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT final_status, count(*) AS count, count(overridden_by) AS overridden
                FROM attendance_records
                WHERE session_id = ?
                GROUP BY final_status
                """,
                sessionId);
        for (Map<String, Object> row : rows) {
            int count = ((Number) row.get("count")).intValue();
            int overridden = ((Number) row.get("overridden")).intValue();
            summary.computeIfPresent("total", (key, value) -> value + count);
            summary.put(String.valueOf(row.get("final_status")).toLowerCase(Locale.ROOT), count);
            summary.computeIfPresent("overridden", (key, value) -> value + overridden);
        }
        return summary;
    }

    private void assertSessionOpen(UUID sessionId) {
        String status = sessionStatus(sessionId);
        if (!"OPEN".equals(status)) {
            throw new AppException("ATT-003", "Attendance session is already closed", HttpStatus.CONFLICT);
        }
    }

    private String sessionStatus(UUID sessionId) {
        try {
            return jdbcTemplate.queryForObject(
                    "SELECT status FROM attendance_sessions WHERE id = ?",
                    String.class,
                    sessionId);
        } catch (EmptyResultDataAccessException exception) {
            throw new AppException("ATT-001", "Attendance session not found", HttpStatus.NOT_FOUND);
        }
    }

    private void ensureStudentExists(UUID studentId) {
        Integer count = jdbcTemplate.queryForObject("SELECT count(*) FROM students WHERE id = ?", Integer.class, studentId);
        if (count == null || count == 0) {
            throw new AppException("ATT-002", "Student not found", HttpStatus.NOT_FOUND);
        }
    }

    private String normalizeSessionType(String sessionType) {
        String normalized = StringUtils.hasText(sessionType) ? sessionType.trim().toUpperCase(Locale.ROOT) : "FACE";
        if (!List.of("FACE", "MANUAL", "MIXED").contains(normalized)) {
            throw new AppException("ATT-006", "Invalid attendance session type", HttpStatus.BAD_REQUEST);
        }
        return normalized;
    }

    private String normalizeFinalStatus(String finalStatus) {
        String normalized = finalStatus == null ? "" : finalStatus.trim().toUpperCase(Locale.ROOT);
        if (!VALID_FINAL_STATUSES.contains(normalized) || "PENDING".equals(normalized)) {
            throw new AppException("ATT-007", "Invalid final attendance status", HttpStatus.BAD_REQUEST);
        }
        return normalized;
    }

    private void writeAudit(UUID sessionId, UUID studentId, UUID actorId, String action, String reason, Object payload) {
        jdbcTemplate.update("""
                INSERT INTO attendance_audit_events
                    (id, session_id, student_id, actor_id, action, reason, payload, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?::jsonb, now())
                """,
                UUID.randomUUID(),
                sessionId,
                studentId,
                actorId,
                action,
                reason,
                toJson(payload));
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new AppException("ATT-008", "Unable to serialize attendance payload", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private record StudentRosterItem(UUID studentId, UUID schoolId) {
    }
}
