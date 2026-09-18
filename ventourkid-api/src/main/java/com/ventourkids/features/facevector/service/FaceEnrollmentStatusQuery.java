package com.ventourkids.features.facevector.service;

import com.ventourkids.features.facevector.dto.FaceEnrollmentReminderCandidate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Shared SQL for computing face enrollment completeness (ACTIVE embedding vs missing).
 * Aligns with parent dashboard / Face Ops status semantics.
 */
@Service
public class FaceEnrollmentStatusQuery {
    public static final String ACTIVE = "ACTIVE";
    public static final String ENROLLING = "ENROLLING";
    public static final String NEEDS_RECAPTURE = "NEEDS_RECAPTURE";
    public static final String NOT_ENROLLED = "NOT_ENROLLED";

    private final NamedParameterJdbcTemplate namedParameterJdbcTemplate;
    private volatile Boolean hasEnrollmentCaptureTable;
    private volatile Boolean hasFaceEmbeddingTable;

    public FaceEnrollmentStatusQuery(NamedParameterJdbcTemplate namedParameterJdbcTemplate) {
        this.namedParameterJdbcTemplate = namedParameterJdbcTemplate;
    }

    /**
     * Batch resolve enrollment status for roster student ids.
     */
    public Map<UUID, String> statusesFor(Collection<UUID> rosterStudentIds) {
        if (rosterStudentIds == null || rosterStudentIds.isEmpty()) {
            return Map.of();
        }
        List<UUID> ids = rosterStudentIds.stream().distinct().toList();
        if (!hasFaceEmbeddingTable()) {
            Map<UUID, String> fallback = new HashMap<>();
            for (UUID id : ids) {
                fallback.put(id, NOT_ENROLLED);
            }
            return Collections.unmodifiableMap(fallback);
        }
        String sql = """
                SELECT brs.id AS roster_student_id,
                       %s AS face_status
                FROM booking_roster_students brs
                WHERE brs.id IN (:ids)
                """.formatted(statusCaseExpression("brs"));

        MapSqlParameterSource params = new MapSqlParameterSource("ids", ids);
        Map<UUID, String> result = new HashMap<>();
        namedParameterJdbcTemplate.query(sql, params, (rs) -> {
            UUID id = rs.getObject("roster_student_id", UUID.class);
            String status = rs.getString("face_status");
            result.put(id, status == null ? NOT_ENROLLED : status);
        });
        for (UUID id : ids) {
            result.putIfAbsent(id, NOT_ENROLLED);
        }
        return Collections.unmodifiableMap(result);
    }

    /**
     * Count ACTIVE roster students that have a primary ACTIVE face embedding for a plan.
     */
    public long countEnrolledActive(UUID operationPlanId) {
        if (operationPlanId == null || !hasFaceEmbeddingTable()) {
            return 0L;
        }
        Long count = namedParameterJdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM booking_roster_students brs
                WHERE brs.operation_plan_id = :operationPlanId
                  AND brs.roster_status = 'ACTIVE'
                  AND EXISTS (
                      SELECT 1 FROM face_embedding fe
                      WHERE fe.roster_student_id = brs.id
                        AND fe.status = 'ACTIVE'
                        AND fe.is_primary = true
                  )
                """,
                new MapSqlParameterSource("operationPlanId", operationPlanId),
                Long.class);
        return count == null ? 0L : count;
    }

    /**
     * ACTIVE students with FACE_ATTENDANCE granted who still lack an ACTIVE primary embedding.
     */
    public long countConsentedMissingEmbedding(UUID operationPlanId) {
        if (operationPlanId == null || !hasFaceEmbeddingTable()) {
            return 0L;
        }
        Long count = namedParameterJdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM booking_roster_students brs
                JOIN authorization_records ar
                  ON ar.operation_plan_id = brs.operation_plan_id
                 AND ar.roster_student_id = brs.id
                 AND ar.scope = 'FACE_ATTENDANCE'
                 AND ar.authorized = true
                 AND ar.superseded_at IS NULL
                WHERE brs.operation_plan_id = :operationPlanId
                  AND brs.roster_status = 'ACTIVE'
                  AND NOT EXISTS (
                      SELECT 1
                      FROM face_embedding fe
                      WHERE fe.roster_student_id = brs.id
                        AND fe.status = 'ACTIVE'
                        AND fe.is_primary = true
                  )
                """,
                new MapSqlParameterSource("operationPlanId", operationPlanId),
                Long.class);
        return count == null ? 0L : count;
    }

    /** Roster student IDs with FACE_ATTENDANCE granted but no ACTIVE primary embedding. */
    public List<UUID> listConsentedMissingRosterStudentIds(UUID operationPlanId) {
        if (operationPlanId == null || !hasFaceEmbeddingTable()) {
            return List.of();
        }
        return namedParameterJdbcTemplate.query("""
                SELECT brs.id
                FROM booking_roster_students brs
                JOIN authorization_records ar
                  ON ar.operation_plan_id = brs.operation_plan_id
                 AND ar.roster_student_id = brs.id
                 AND ar.scope = 'FACE_ATTENDANCE'
                 AND ar.authorized = true
                 AND ar.superseded_at IS NULL
                WHERE brs.operation_plan_id = :operationPlanId
                  AND brs.roster_status = 'ACTIVE'
                  AND NOT EXISTS (
                      SELECT 1
                      FROM face_embedding fe
                      WHERE fe.roster_student_id = brs.id
                        AND fe.status = 'ACTIVE'
                        AND fe.is_primary = true
                  )
                ORDER BY brs.class_name, brs.full_name_masked
                """,
                new MapSqlParameterSource("operationPlanId", operationPlanId),
                (rs, rowNum) -> rs.getObject("id", UUID.class));
    }

    /**
     * Plans due for a face-enrollment reminder. New consent packages supply their own
     * {@code faceEnrollmentReminderDays}; plans without that snapshot keep the configured
     * fallback offsets for backward compatibility.
     */
    public List<FaceEnrollmentReminderCandidate> findPlansDueForFaceReminder(
            LocalDate today,
            Collection<Integer> dayOffsets) {
        return findPlansDueForFaceReminder(today, LocalTime.of(8, 0), dayOffsets);
    }

    public List<FaceEnrollmentReminderCandidate> findPlansDueForFaceReminder(
            LocalDate today,
            LocalTime reminderTime,
            Collection<Integer> dayOffsets) {
        if (today == null || dayOffsets == null || dayOffsets.isEmpty() || !hasFaceEmbeddingTable()) {
            return List.of();
        }
        List<Integer> offsets = dayOffsets.stream()
                .filter(offset -> offset != null && offset > 0)
                .distinct()
                .sorted()
                .toList();
        if (offsets.isEmpty()) {
            return List.of();
        }
        List<LocalDate> fallbackTargetDates = offsets.stream().map(today::plusDays).toList();
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("today", today)
                .addValue("reminderTime", reminderTime == null ? "08:00" : reminderTime.toString().substring(0, 5))
                .addValue("fallbackTargetDates", fallbackTargetDates);

        List<FaceEnrollmentReminderCandidate> rows = namedParameterJdbcTemplate.query("""
                SELECT
                    op.id AS plan_id,
                    op.booking_id,
                    op.lead_operator_staff_profile_id,
                    COALESCE(op.planned_date, b.desired_tour_date) AS tour_date,
                    (COALESCE(op.planned_date, b.desired_tour_date) - CAST(:today AS date)) AS days_before,
                    (
                        SELECT COUNT(*)
                        FROM booking_roster_students brs
                        JOIN authorization_records ar
                          ON ar.operation_plan_id = brs.operation_plan_id
                         AND ar.roster_student_id = brs.id
                         AND ar.scope = 'FACE_ATTENDANCE'
                         AND ar.authorized = true
                         AND ar.superseded_at IS NULL
                        WHERE brs.operation_plan_id = op.id
                          AND brs.roster_status = 'ACTIVE'
                          AND NOT EXISTS (
                              SELECT 1
                              FROM face_embedding fe
                              WHERE fe.roster_student_id = brs.id
                                AND fe.status = 'ACTIVE'
                                AND fe.is_primary = true
                          )
                    ) AS missing_count
                FROM operation_plans op
                JOIN bookings b ON b.id = op.booking_id
                WHERE op.status NOT IN ('COMPLETED', 'CANCELLED')
                  AND (
                      (
                          jsonb_typeof(op.parent_consent_package -> 'faceEnrollmentReminders') = 'array'
                          AND EXISTS (
                              SELECT 1 FROM jsonb_array_elements(op.parent_consent_package -> 'faceEnrollmentReminders') AS reminder(item)
                              WHERE reminder.item ->> 'daysBefore' ~ '^[0-9]+$'
                                AND (reminder.item ->> 'daysBefore')::integer = (COALESCE(op.planned_date, b.desired_tour_date) - CAST(:today AS date))
                                AND COALESCE(reminder.item ->> 'time', '08:00') = :reminderTime
                          )
                      )
                      OR (
                          NOT COALESCE(jsonb_exists(op.parent_consent_package, 'faceEnrollmentReminders'), false)
                          AND :reminderTime = '08:00'
                          AND (
                              (jsonb_typeof(op.parent_consent_package -> 'faceEnrollmentReminderDays') = 'array'
                               AND EXISTS (SELECT 1 FROM jsonb_array_elements_text(op.parent_consent_package -> 'faceEnrollmentReminderDays') AS reminder(day)
                                           WHERE reminder.day ~ '^[0-9]+$' AND reminder.day::integer = (COALESCE(op.planned_date, b.desired_tour_date) - CAST(:today AS date))))
                              OR (NOT COALESCE(jsonb_exists(op.parent_consent_package, 'faceEnrollmentReminderDays'), false)
                                  AND COALESCE(op.planned_date, b.desired_tour_date) IN (:fallbackTargetDates))
                          )
                      )
                  )
                """,
                params,
                (rs, rowNum) -> new FaceEnrollmentReminderCandidate(
                        rs.getObject("plan_id", UUID.class),
                        rs.getObject("booking_id", UUID.class),
                        rs.getObject("lead_operator_staff_profile_id", UUID.class),
                        rs.getObject("tour_date", LocalDate.class),
                        rs.getInt("days_before"),
                        rs.getLong("missing_count")));

        List<FaceEnrollmentReminderCandidate> result = new ArrayList<>();
        for (FaceEnrollmentReminderCandidate row : rows) {
            if (row.missingCount() > 0) {
                result.add(row);
            }
        }
        return List.copyOf(result);
    }

    public String statusFor(UUID rosterStudentId) {
        if (rosterStudentId == null) {
            return NOT_ENROLLED;
        }
        return statusesFor(List.of(rosterStudentId)).getOrDefault(rosterStudentId, NOT_ENROLLED);
    }

    private String statusCaseExpression(String alias) {
        if (hasEnrollmentCaptureTable()) {
            return """
                    CASE
                        WHEN EXISTS (
                            SELECT 1 FROM face_embedding fe
                            WHERE fe.roster_student_id = %1$s.id
                              AND fe.status = 'ACTIVE'
                              AND fe.is_primary = true
                        ) THEN 'ACTIVE'
                        WHEN EXISTS (
                            SELECT 1 FROM face_enrollment_capture fec
                            WHERE fec.roster_student_id = %1$s.id
                              AND fec.accepted = true
                        ) THEN 'NEEDS_RECAPTURE'
                        WHEN %1$s.profile_image_url IS NOT NULL THEN 'ENROLLING'
                        ELSE 'NOT_ENROLLED'
                    END
                    """.formatted(alias);
        }
        return """
                CASE
                    WHEN EXISTS (
                        SELECT 1 FROM face_embedding fe
                        WHERE fe.roster_student_id = %1$s.id
                          AND fe.status = 'ACTIVE'
                          AND fe.is_primary = true
                    ) THEN 'ACTIVE'
                    WHEN %1$s.profile_image_url IS NOT NULL THEN 'ENROLLING'
                    ELSE 'NOT_ENROLLED'
                END
                """.formatted(alias);
    }

    private boolean hasFaceEmbeddingTable() {
        Boolean cached = hasFaceEmbeddingTable;
        if (cached != null) {
            return cached;
        }
        Boolean exists = namedParameterJdbcTemplate.getJdbcTemplate().queryForObject("""
                SELECT EXISTS (
                    SELECT 1
                    FROM information_schema.tables
                    WHERE table_schema = 'public'
                      AND table_name = 'face_embedding'
                )
                """,
                Boolean.class);
        hasFaceEmbeddingTable = Boolean.TRUE.equals(exists);
        return hasFaceEmbeddingTable;
    }

    private boolean hasEnrollmentCaptureTable() {
        Boolean cached = hasEnrollmentCaptureTable;
        if (cached != null) {
            return cached;
        }
        Boolean exists = namedParameterJdbcTemplate.getJdbcTemplate().queryForObject("""
                SELECT EXISTS (
                    SELECT 1
                    FROM information_schema.tables
                    WHERE table_schema = 'public'
                      AND table_name = 'face_enrollment_capture'
                )
                """,
                Boolean.class);
        hasEnrollmentCaptureTable = Boolean.TRUE.equals(exists);
        return hasEnrollmentCaptureTable;
    }
}
