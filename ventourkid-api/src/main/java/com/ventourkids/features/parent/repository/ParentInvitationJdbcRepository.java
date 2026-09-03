package com.ventourkids.features.parent.repository;

import com.ventourkids.features.parent.dto.FieldInvitationItemResult;
import com.ventourkids.features.parent.dto.ParentInvitationItemResult;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * JDBC repository for parent invitation and accompanying-field invitation queries.
 * Covers Track A (Guardian) and Track B (Field Adult) invitation data access.
 */
@Repository
public class ParentInvitationJdbcRepository {

    private final JdbcTemplate jdbcTemplate;

    public ParentInvitationJdbcRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    // =========================================================================
    // Operation plan helpers (shared by Track A and Track B)
    // =========================================================================

    public boolean existsOperationPlan(UUID operationPlanId) {
        List<UUID> rows = jdbcTemplate.query(
                "SELECT id FROM operation_plans WHERE id = ? LIMIT 1",
                (rs, rowNum) -> rs.getObject("id", UUID.class),
                operationPlanId);
        return !rows.isEmpty();
    }

    public String findTourName(UUID operationPlanId) {
        List<String> names = jdbcTemplate.query("""
                SELECT COALESCE(tp.name, 'Tour') AS tour_name
                FROM operation_plans op
                JOIN bookings b ON b.id = op.booking_id
                LEFT JOIN tour_packages tp ON tp.id = b.tour_package_id
                WHERE op.id = ?
                LIMIT 1
                """,
                (rs, rowNum) -> rs.getString("tour_name"),
                operationPlanId);
        return names.isEmpty() ? null : names.get(0);
    }

    // =========================================================================
    // Track A — Guardian invitation queries
    // =========================================================================

    /**
     * Raw roster student row returned to the service for decryption.
     */
    public record RosterStudentRow(
            UUID id,
            String studentNameMasked,
            String parentNameEncrypted,
            String parentPhoneEncrypted,
            String parentPhoneMasked,
            String parentEmailEncrypted,
            LocalDate tourDate) {}

    public RosterStudentRow findRosterStudent(UUID rosterStudentId, UUID operationPlanId) {
        List<RosterStudentRow> rows = jdbcTemplate.query("""
                SELECT brs.id,
                       brs.full_name_masked AS student_name,
                       brs.parent_name_encrypted,
                       brs.parent_phone_encrypted,
                       brs.parent_phone_masked,
                       brs.parent_email_encrypted,
                       b.desired_tour_date AS tour_date
                FROM booking_roster_students brs
                JOIN operation_plans op ON op.id = brs.operation_plan_id
                JOIN bookings b ON b.id = op.booking_id
                WHERE brs.id = ?
                  AND brs.operation_plan_id = ?
                  AND brs.roster_status = 'ACTIVE'
                  AND brs.anonymized_at IS NULL
                LIMIT 1
                """,
                (rs, rowNum) -> new RosterStudentRow(
                        rs.getObject("id", UUID.class),
                        rs.getString("student_name"),
                        rs.getString("parent_name_encrypted"),
                        rs.getString("parent_phone_encrypted"),
                        rs.getString("parent_phone_masked"),
                        rs.getString("parent_email_encrypted"),
                        rs.getDate("tour_date") == null ? null : rs.getDate("tour_date").toLocalDate()),
                rosterStudentId, operationPlanId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public int countActiveParentLinks(UUID rosterStudentId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM parent_links
                WHERE roster_student_id = ?
                  AND status = 'ACTIVE'
                  AND (expires_at IS NULL OR expires_at > now())
                """, Integer.class, rosterStudentId);
        return count != null ? count : 0;
    }

    public int countActiveParentLinksExcluding(UUID rosterStudentId, UUID excludingParentProfileId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM parent_links
                WHERE roster_student_id = ?
                  AND status = 'ACTIVE'
                  AND (expires_at IS NULL OR expires_at > now())
                  AND parent_profile_id <> ?
                """, Integer.class, rosterStudentId, excludingParentProfileId);
        return count != null ? count : 0;
    }

    public void upsertTripLink(UUID parentProfileId, UUID operationPlanId, UUID rosterStudentId,
                               String contactPhone, Timestamp expiresAt) {
        int updated = jdbcTemplate.update("""
                UPDATE parent_links
                SET status = 'ACTIVE',
                    contact_phone = ?,
                    expires_at = ?,
                    revoked_at = NULL,
                    updated_at = now()
                WHERE parent_profile_id = ?
                  AND operation_plan_id = ?
                  AND roster_student_id = ?
                """, contactPhone, expiresAt, parentProfileId, operationPlanId, rosterStudentId);
        if (updated == 0) {
            jdbcTemplate.update("""
                    INSERT INTO parent_links
                        (id, parent_profile_id, operation_plan_id, roster_student_id, status, link_type,
                         contact_phone, linked_at, expires_at, created_at, updated_at)
                    VALUES (?, ?, ?, ?, 'ACTIVE', 'TRIP', ?, now(), ?, now(), now())
                    """, UUID.randomUUID(), parentProfileId, operationPlanId,
                    rosterStudentId, contactPhone, expiresAt);
        }
    }

    public List<ParentInvitationItemResult> findGuardianInvitationStatuses(UUID operationPlanId) {
        return jdbcTemplate.query("""
                SELECT brs.id AS roster_student_id,
                       brs.full_name_masked AS student_display_name,
                       brs.parent_phone_masked,
                       a.id AS account_id,
                       pi.id AS invitation_id,
                       pi.status AS invitation_status,
                       a.must_change_password
                FROM booking_roster_students brs
                LEFT JOIN parent_links pl
                       ON pl.roster_student_id = brs.id
                      AND pl.operation_plan_id = brs.operation_plan_id
                      AND pl.link_type = 'TRIP'
                      AND pl.status = 'ACTIVE'
                      AND (pl.expires_at IS NULL OR pl.expires_at > now())
                LEFT JOIN user_profiles up
                       ON up.id = pl.parent_profile_id
                      AND up.role_type = 'PARENT'
                LEFT JOIN accounts a ON a.id = up.account_id
                LEFT JOIN LATERAL (
                       SELECT i.id, i.status
                       FROM parent_invitations i
                       WHERE i.account_id = a.id
                         AND i.operation_plan_id = brs.operation_plan_id
                         AND i.invite_kind = 'GUARDIAN'
                       ORDER BY i.created_at DESC
                       LIMIT 1
                ) pi ON true
                WHERE brs.operation_plan_id = ?
                  AND brs.roster_status = 'ACTIVE'
                ORDER BY brs.created_at ASC
                """,
                (rs, rowNum) -> {
                    String invStatus = rs.getString("invitation_status");
                    Boolean mustChange = rs.getObject("must_change_password", Boolean.class);
                    UUID accountId = rs.getObject("account_id", UUID.class);
                    String outcome;
                    if (accountId != null && Boolean.FALSE.equals(mustChange)) {
                        outcome = "LINKED_EXISTING_ACTIVE";
                    } else {
                        outcome = resolveOutcomeFromStatus(invStatus, mustChange);
                    }
                    return new ParentInvitationItemResult(
                            rs.getObject("roster_student_id", UUID.class),
                            rs.getString("student_display_name"),
                            rs.getString("parent_phone_masked"),
                            accountId,
                            rs.getObject("invitation_id", UUID.class),
                            outcome, null, null);
                },
                operationPlanId);
    }

    private static String resolveOutcomeFromStatus(String invStatus, Boolean mustChangePassword) {
        if (invStatus == null) return "NOT_INVITED";
        return switch (invStatus) {
            case "PENDING"  -> mustChangePassword == Boolean.TRUE ? "INVITED" : "LINKED_EXISTING_ACTIVE";
            case "ACCEPTED" -> "LINKED_EXISTING_ACTIVE";
            case "EXPIRED"  -> "EXPIRED";
            case "REVOKED"  -> "REVOKED";
            default         -> invStatus;
        };
    }

    // =========================================================================
    // Track B — Field adult invitation queries
    // =========================================================================

    public LocalDate findTourDate(UUID operationPlanId) {
        List<LocalDate> rows = jdbcTemplate.query("""
                SELECT b.desired_tour_date FROM operation_plans op
                JOIN bookings b ON b.id = op.booking_id
                WHERE op.id = ? LIMIT 1
                """,
                (rs, rowNum) -> rs.getDate("desired_tour_date") == null
                        ? null : rs.getDate("desired_tour_date").toLocalDate(),
                operationPlanId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public void updateAccompanyingProvisioned(UUID accompanyingId, UUID accountId,
                                              UUID profileId, String provisionStatus) {
        jdbcTemplate.update("""
                UPDATE booking_roster_accompanying
                SET account_id = ?,
                    user_profile_id = ?,
                    account_provision_status = ?,
                    updated_at = now()
                WHERE id = ?
                """,
                accountId,
                profileId,
                provisionStatus,
                accompanyingId);
    }

    public List<FieldInvitationItemResult> findFieldInvitationStatuses(UUID operationPlanId) {
        return jdbcTemplate.query("""
                SELECT bra.id AS accompanying_id,
                       bra.full_name_masked,
                       bra.phone_masked,
                       bra.participant_role,
                       bra.account_id,
                       bra.account_provision_status,
                       pi.id AS invitation_id,
                       tfg.id AS grant_id
                FROM booking_roster_accompanying bra
                LEFT JOIN parent_invitations pi
                       ON pi.account_id = bra.account_id
                      AND pi.operation_plan_id = bra.operation_plan_id
                      AND pi.invite_kind = 'FIELD_ADULT'
                      AND pi.status = 'PENDING'
                LEFT JOIN trip_field_grants tfg
                       ON tfg.accompanying_id = bra.id
                      AND tfg.status = 'ACTIVE'
                WHERE bra.operation_plan_id = ?
                  AND bra.roster_status = 'ACTIVE'
                ORDER BY bra.created_at ASC
                """,
                (rs, rowNum) -> new FieldInvitationItemResult(
                        rs.getObject("accompanying_id", UUID.class),
                        rs.getString("full_name_masked"),
                        rs.getString("phone_masked"),
                        null,
                        null,
                        rs.getString("participant_role"),
                        rs.getObject("account_id", UUID.class),
                        rs.getObject("invitation_id", UUID.class),
                        rs.getObject("grant_id", UUID.class),
                        resolveFieldOutcome(rs.getString("account_provision_status")),
                        null, null),
                operationPlanId);
    }

    private static String resolveFieldOutcome(String provisionStatus) {
        if (provisionStatus == null) return "NOT_INVITED";
        return switch (provisionStatus) {
            case "PROVISIONED"     -> "INVITED";
            case "LINKED_EXISTING" -> "LINKED_EXISTING";
            case "PENDING"         -> "NOT_INVITED";
            case "FAILED"          -> "FAILED";
            default                -> provisionStatus;
        };
    }
}
