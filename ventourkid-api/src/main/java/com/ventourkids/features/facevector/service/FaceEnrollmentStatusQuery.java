package com.ventourkids.features.facevector.service;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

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
        if (operationPlanId == null) {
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
