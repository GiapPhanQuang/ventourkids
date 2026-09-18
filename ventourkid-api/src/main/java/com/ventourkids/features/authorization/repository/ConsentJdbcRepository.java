package com.ventourkids.features.authorization.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Repository
public class ConsentJdbcRepository {

    private final JdbcTemplate jdbcTemplate;

    public ConsentJdbcRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<OverdueStudentRow> findOverduePendingFaceConsentStudents() {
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
                (rs, rowNum) -> new OverdueStudentRow(
                        rs.getObject("plan_id", UUID.class),
                        rs.getObject("roster_student_id", UUID.class),
                        toInstant(rs.getTimestamp("deadline_at"))));
    }

    public int patchPendingTripLinkAttrs(UUID planId, UUID rosterStudentId, String jsonPatch) {
        return jdbcTemplate.update("""
                UPDATE parent_links
                SET attrs = attrs || CAST(? AS jsonb), updated_at = now()
                WHERE operation_plan_id = ?
                  AND roster_student_id = ?
                  AND link_type = 'TRIP'
                  AND status = 'ACTIVE'
                  AND COALESCE(attrs->>'consentStatus', 'PENDING') = 'PENDING'
                """,
                jsonPatch,
                planId,
                rosterStudentId);
    }

    private static Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    public record OverdueStudentRow(UUID planId, UUID rosterStudentId, Instant deadlineAt) {
    }

    // =========================================================================
    // Consent invitation support
    // =========================================================================

    public record ConsentLinkRow(UUID id, UUID accountId, String attrsJson) {}

    public record PublicConsentLinkRow(
            UUID linkId, UUID operationPlanId, UUID rosterStudentId, UUID accountId,
            String attrsJson, String consentStatus,
            String fullNameEncrypted, String fullNameMasked,
            String parentEmailEncrypted, String tourName) {}

    public List<Map<String, Object>> findConsentStatuses(UUID planId) {
        // Prefer authorization_records (source of truth for Ops READY / face gate).
        // parent_links.attrs.consentStatus can lag when parents respond via mobile app.
        return jdbcTemplate.queryForList("""
                SELECT brs.id, brs.full_name_encrypted, brs.full_name_masked, brs.class_name,
                       (NULLIF(brs.parent_email_encrypted, '') IS NOT NULL) has_parent_email,
                       (NULLIF(brs.parent_phone_encrypted, '') IS NOT NULL) has_parent_phone,
                       CASE
                         WHEN EXISTS (
                           SELECT 1 FROM authorization_records ar
                           WHERE ar.operation_plan_id = brs.operation_plan_id
                             AND ar.roster_student_id = brs.id
                             AND ar.scope = 'FACE_ATTENDANCE'
                             AND ar.authorized = true
                             AND ar.superseded_at IS NULL
                         ) THEN 'CONFIRMED'
                         WHEN EXISTS (
                           SELECT 1 FROM authorization_records ar
                           WHERE ar.operation_plan_id = brs.operation_plan_id
                             AND ar.roster_student_id = brs.id
                             AND ar.scope = 'FACE_ATTENDANCE'
                             AND ar.authorized = false
                             AND ar.superseded_at IS NULL
                         ) THEN 'DECLINED'
                         ELSE COALESCE(pl.attrs->>'consentStatus', 'PENDING')
                       END AS consent_status,
                       pl.attrs->>'consentSentAt' sent_at,
                       COALESCE(
                         pl.attrs->>'consentRespondedAt',
                         (SELECT ar.confirmed_at::text
                          FROM authorization_records ar
                          WHERE ar.operation_plan_id = brs.operation_plan_id
                            AND ar.roster_student_id = brs.id
                            AND ar.scope = 'FACE_ATTENDANCE'
                            AND ar.superseded_at IS NULL
                          ORDER BY ar.confirmed_at DESC NULLS LAST
                          LIMIT 1)
                       ) responded_at,
                       pl.attrs->>'consentDeliveryStatus' delivery_status,
                       pl.attrs->>'consentDeliveryChannels' delivery_channels
                FROM booking_roster_students brs
                LEFT JOIN LATERAL (
                    SELECT candidate.attrs
                    FROM parent_links candidate
                    WHERE candidate.operation_plan_id=brs.operation_plan_id
                      AND candidate.roster_student_id=brs.id
                      AND candidate.link_type='TRIP' AND candidate.status='ACTIVE'
                    ORDER BY candidate.updated_at DESC
                    LIMIT 1
                ) pl ON true
                WHERE brs.operation_plan_id=? AND brs.roster_status='ACTIVE'
                ORDER BY brs.class_name, brs.row_number
                """, planId);
    }

    /** Merge attrs on the latest ACTIVE TRIP parent_link for a roster student (no-op if none). */
    public int patchActiveTripLinkAttrs(UUID planId, UUID rosterStudentId, String jsonPatch) {
        return jdbcTemplate.update("""
                UPDATE parent_links
                SET attrs = attrs || CAST(? AS jsonb), updated_at = now()
                WHERE id = (
                    SELECT candidate.id
                    FROM parent_links candidate
                    WHERE candidate.operation_plan_id = ?
                      AND candidate.roster_student_id = ?
                      AND candidate.link_type = 'TRIP'
                      AND candidate.status = 'ACTIVE'
                    ORDER BY candidate.updated_at DESC
                    LIMIT 1
                )
                """,
                jsonPatch,
                planId,
                rosterStudentId);
    }

    public boolean isSchoolAllowed(UUID planId, UUID schoolRepresentativeProfileId) {
        // School reps live in unified user_profiles (role_type=SCHOOL_REP), not the
        // retired school_representative_profiles table.
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS(
                  SELECT 1
                  FROM operation_plans op
                  JOIN bookings b ON b.id = op.booking_id
                  JOIN user_profiles srp
                    ON srp.school_id = b.school_id
                   AND srp.role_type = 'SCHOOL_REP'
                  WHERE op.id = ?
                    AND srp.id = ?
                )
                """, Boolean.class, planId, schoolRepresentativeProfileId));
    }

    public int markConsentOpened(UUID linkId, String instantStr) {
        return jdbcTemplate.update(
                "UPDATE parent_links SET attrs=jsonb_set(attrs,'{consentOpenedAt}',to_jsonb(?::text),true),updated_at=now() WHERE id=?",
                instantStr, linkId);
    }

    public List<ConsentLinkRow> findActiveLink(UUID planId, UUID studentId) {
        return jdbcTemplate.query("""
                SELECT pl.id, COALESCE(up.account_id,pl.parent_user_id) account_id, pl.attrs FROM parent_links pl
                LEFT JOIN user_profiles up ON up.id=pl.parent_profile_id
                WHERE pl.operation_plan_id=? AND pl.roster_student_id=? AND pl.link_type='TRIP' AND pl.status='ACTIVE'
                ORDER BY CASE WHEN COALESCE(up.account_id,pl.parent_user_id) IS NULL THEN 1 ELSE 0 END, pl.updated_at DESC
                LIMIT 1
                """, (rs, n) -> new ConsentLinkRow(
                        rs.getObject("id", UUID.class),
                        rs.getObject("account_id", UUID.class),
                        rs.getString("attrs")),
                planId, studentId);
    }

    public void insertTripLink(UUID linkId, UUID studentId, UUID planId, UUID schoolId, String displayName) {
        jdbcTemplate.update("""
                INSERT INTO parent_links
                    (id, link_type, roster_student_id, operation_plan_id, school_id, status,
                     student_display_name, linked_at, verified_by_system, attrs, created_at, updated_at)
                VALUES (?, 'TRIP', ?, ?, ?, 'ACTIVE', ?, now(), false, '{}'::jsonb, now(), now())
                """, linkId, studentId, planId, schoolId, displayName);
    }

    public List<PublicConsentLinkRow> findByTokenHash(String hash) {
        return jdbcTemplate.query("""
                SELECT pl.id,pl.operation_plan_id,pl.roster_student_id,COALESCE(up.account_id,pl.parent_user_id) account_id,
                       pl.attrs,COALESCE(pl.attrs->>'consentStatus','PENDING') consent_status,
                        brs.full_name_encrypted,brs.full_name_masked,brs.parent_email_encrypted,
                       COALESCE(tp.name,'Hoạt động trải nghiệm') tour_name
                FROM parent_links pl JOIN booking_roster_students brs ON brs.id=pl.roster_student_id
                LEFT JOIN user_profiles up ON up.id=pl.parent_profile_id JOIN operation_plans op ON op.id=pl.operation_plan_id
                JOIN bookings b ON b.id=op.booking_id LEFT JOIN tour_packages tp ON tp.id=b.tour_package_id
                WHERE pl.attrs->>'consentTokenHash'=? AND pl.status='ACTIVE'
                """, (rs, n) -> new PublicConsentLinkRow(
                        rs.getObject("id", UUID.class),
                        rs.getObject("operation_plan_id", UUID.class),
                        rs.getObject("roster_student_id", UUID.class),
                        rs.getObject("account_id", UUID.class),
                        rs.getString("attrs"),
                        rs.getString("consent_status"),
                        rs.getString("full_name_encrypted"),
                        rs.getString("full_name_masked"),
                        rs.getString("parent_email_encrypted"),
                        rs.getString("tour_name")),
                hash);
    }

    public int updateLinkAttrs(UUID id, String jsonPatch) {
        return jdbcTemplate.update(
                "UPDATE parent_links SET attrs=attrs || CAST(? AS jsonb),updated_at=now() WHERE id=?",
                jsonPatch, id);
    }

    public String findTourName(UUID planId) {
        return jdbcTemplate.queryForObject(
                "SELECT COALESCE(tp.name,'Hoạt động trải nghiệm') FROM operation_plans op JOIN bookings b ON b.id=op.booking_id LEFT JOIN tour_packages tp ON tp.id=b.tour_package_id WHERE op.id=?",
                String.class, planId);
    }
}
