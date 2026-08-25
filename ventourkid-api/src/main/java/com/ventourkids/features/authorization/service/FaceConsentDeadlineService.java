package com.ventourkids.features.authorization.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.authorization.entity.AuthorizationRecord;
import com.ventourkids.features.authorization.entity.AuthorizationScope;
import com.ventourkids.features.authorization.repository.AuthorizationRecordRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * When a plan's FACE consent package deadline has passed and an ACTIVE student still has
 * {@code parent_links.attrs.consentStatus = PENDING} on the latest send, record an explicit
 * decline (default-deny). Already-granted FACE consent is never overwritten.
 * GPS / media / livestream remain mandatory tour terms and are not written here.
 */
@Service
public class FaceConsentDeadlineService {

    private static final Logger log = LoggerFactory.getLogger(FaceConsentDeadlineService.class);

    private final JdbcTemplate jdbcTemplate;
    private final AuthorizationRecordRepository authorizationRecordRepository;
    private final ObjectMapper objectMapper;

    public FaceConsentDeadlineService(
            JdbcTemplate jdbcTemplate,
            AuthorizationRecordRepository authorizationRecordRepository,
            ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.authorizationRecordRepository = authorizationRecordRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public int autoDeclineOverdueFaceConsents() {
        Instant now = Instant.now();
        List<OverdueStudent> overdue = findOverduePendingStudents();
        int inserted = 0;
        for (OverdueStudent row : overdue) {
            if (authorizationRecordRepository.isAuthorized(
                    row.planId(), row.rosterStudentId(), AuthorizationScope.FACE_ATTENDANCE)) {
                continue;
            }
            // Supersede every non-superseded row (handles duplicate ACTIVE rows safely).
            authorizationRecordRepository.supersedeActive(
                    row.planId(), row.rosterStudentId(), AuthorizationScope.FACE_ATTENDANCE, now);
            AuthorizationRecord record = new AuthorizationRecord();
            record.setOperationPlanId(row.planId());
            record.setRosterStudentId(row.rosterStudentId());
            record.setScope(AuthorizationScope.FACE_ATTENDANCE);
            record.setAuthorized(false);
            record.setConfirmationChannel(AuthorizationRecord.CHANNEL_DEADLINE_TIMEOUT);
            record.setReason("Parent did not respond to FACE_ATTENDANCE consent before package deadline; default decline");
            record.setConfirmationNote("Auto-declined after consent deadline");
            record.setConfirmedBy(null);
            record.setConfirmedAt(now);
            Map<String, Object> proof = new LinkedHashMap<>();
            proof.put("verificationMethod", "DEADLINE_TIMEOUT");
            proof.put("verifiedAt", now.toString());
            if (row.deadlineAt() != null) {
                proof.put("deadlineAt", row.deadlineAt().toString());
            }
            record.setConsentProof(proof);
            authorizationRecordRepository.save(record);
            syncParentLinkDeclined(row.planId(), row.rosterStudentId(), now);
            inserted++;
        }
        if (inserted > 0) {
            log.info("FACE consent deadline: auto-declined {} student(s)", inserted);
        } else {
            log.debug("FACE consent deadline: nothing to auto-decline");
        }
        return inserted;
    }

    /**
     * Latest package deadline has passed and the trip parent link is still PENDING
     * (covers first send and resends after prior timeout declines were superseded).
     */
    private List<OverdueStudent> findOverduePendingStudents() {
        return jdbcTemplate.query("""
                SELECT
                    brs.operation_plan_id AS plan_id,
                    brs.id AS roster_student_id,
                    CASE
                        WHEN jsonb_typeof(op.parent_consent_package -> 'deadlineAt') = 'string'
                            THEN NULLIF(op.parent_consent_package ->> 'deadlineAt', '')::timestamptz
                        WHEN jsonb_typeof(op.parent_consent_package -> 'deadlineAt') = 'number'
                            THEN to_timestamp((op.parent_consent_package ->> 'deadlineAt')::double precision)
                        ELSE NULL
                    END AS deadline_at
                FROM booking_roster_students brs
                JOIN operation_plans op ON op.id = brs.operation_plan_id
                JOIN LATERAL (
                    SELECT candidate.attrs
                    FROM parent_links candidate
                    WHERE candidate.operation_plan_id = brs.operation_plan_id
                      AND candidate.roster_student_id = brs.id
                      AND candidate.link_type = 'TRIP'
                      AND candidate.status = 'ACTIVE'
                    ORDER BY candidate.updated_at DESC
                    LIMIT 1
                ) pl ON true
                WHERE brs.roster_status = 'ACTIVE'
                  AND op.status NOT IN ('COMPLETED', 'CANCELLED')
                  AND op.parent_consent_package IS NOT NULL
                  AND jsonb_exists(op.parent_consent_package, 'deadlineAt')
                  AND CASE
                        WHEN jsonb_typeof(op.parent_consent_package -> 'deadlineAt') = 'string'
                            THEN NULLIF(op.parent_consent_package ->> 'deadlineAt', '')::timestamptz
                        WHEN jsonb_typeof(op.parent_consent_package -> 'deadlineAt') = 'number'
                            THEN to_timestamp((op.parent_consent_package ->> 'deadlineAt')::double precision)
                        ELSE NULL
                      END < now()
                  AND COALESCE(pl.attrs->>'consentStatus', 'PENDING') = 'PENDING'
                  AND NOT EXISTS (
                      SELECT 1
                      FROM authorization_records ar
                      WHERE ar.operation_plan_id = brs.operation_plan_id
                        AND ar.roster_student_id = brs.id
                        AND ar.scope = 'FACE_ATTENDANCE'
                        AND ar.authorized = true
                        AND ar.superseded_at IS NULL
                  )
                """,
                (rs, rowNum) -> new OverdueStudent(
                        rs.getObject("plan_id", UUID.class),
                        rs.getObject("roster_student_id", UUID.class),
                        rs.getTimestamp("deadline_at") == null
                                ? null
                                : rs.getTimestamp("deadline_at").toInstant()));
    }

    private void syncParentLinkDeclined(UUID planId, UUID rosterStudentId, Instant respondedAt) {
        Map<String, Object> patch = new LinkedHashMap<>();
        patch.put("consentStatus", "DECLINED");
        patch.put("consentRespondedAt", respondedAt.toString());
        patch.put("consentDeclineReason", "DEADLINE_TIMEOUT");
        try {
            String json = objectMapper.writeValueAsString(patch);
            jdbcTemplate.update("""
                    UPDATE parent_links
                    SET attrs = attrs || CAST(? AS jsonb), updated_at = now()
                    WHERE operation_plan_id = ?
                      AND roster_student_id = ?
                      AND link_type = 'TRIP'
                      AND status = 'ACTIVE'
                      AND COALESCE(attrs->>'consentStatus', 'PENDING') = 'PENDING'
                    """,
                    json,
                    planId,
                    rosterStudentId);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to sync parent_links after deadline decline", e);
        }
    }

    private record OverdueStudent(UUID planId, UUID rosterStudentId, Instant deadlineAt) {
    }
}
