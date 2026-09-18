package com.ventourkids.features.parent.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * JDBC repository for complex parent trip-link queries (multi-join, identity lookup, upsert).
 * Simple entity operations remain in {@link ParentTripLinkRepository} (JPA).
 */
@Repository
public class ParentTripLinkJdbcRepository {

    private final JdbcTemplate jdbcTemplate;

    public ParentTripLinkJdbcRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    // =========================================================================
    // Parent context
    // =========================================================================

    /** Raw row for building the parent context record in the service. */
    public record ParentContextRow(UUID profileId, String phoneNumber, String email) {}

    public Optional<ParentContextRow> findParentContextRow(UUID accountId) {
        List<ParentContextRow> rows = jdbcTemplate.query("""
                SELECT pp.id AS parent_profile_id,
                       a.phone_number, a.email
                FROM user_profiles pp
                JOIN accounts a ON a.id = pp.account_id
                WHERE pp.account_id = ? AND pp.role_type = 'PARENT'
                """,
                (rs, rowNum) -> new ParentContextRow(
                        rs.getObject("parent_profile_id", UUID.class),
                        rs.getString("phone_number"),
                        rs.getString("email")),
                accountId);
        return rows.stream().findFirst();
    }

    // =========================================================================
    // Pending activities
    // =========================================================================

    public record PendingActivityRow(
            UUID operationPlanId,
            UUID bookingId,
            String schoolName,
            String tourName,
            LocalDate tourDate,
            String parentPhoneMasked,
            long pendingStudentCount,
            boolean linkAllowed,
            String blockingReason) {}

    public List<PendingActivityRow> findPendingActivities(UUID profileId, String emailHash, java.sql.Date today) {
        return jdbcTemplate.query("""
                SELECT op.id AS operation_plan_id,
                       b.id AS booking_id,
                       sch.name AS school_name,
                       COALESCE(tp.name, 'Hoạt động trải nghiệm') AS tour_name,
                       b.desired_tour_date AS tour_date,
                       MIN(brs.parent_phone_masked) AS parent_phone_masked,
                       COUNT(DISTINCT brs.id) AS pending_student_count,
                       CASE WHEN b.desired_tour_date < ? THEN false ELSE true END AS link_allowed,
                       CASE WHEN b.desired_tour_date < ? THEN 'TOUR_DATE_PASSED' ELSE NULL END AS blocking_reason
                FROM booking_roster_students brs
                JOIN schools sch ON sch.id = brs.school_id
                JOIN operation_plans op ON op.id = brs.operation_plan_id
                JOIN bookings b ON b.id = op.booking_id
                LEFT JOIN tour_packages tp ON tp.id = b.tour_package_id
                LEFT JOIN parent_links ptl
                       ON ptl.parent_profile_id = ?
                      AND ptl.operation_plan_id = op.id
                   AND ptl.roster_student_id = brs.id
                   AND ptl.status = 'ACTIVE'
                   AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
                WHERE brs.parent_email_hash = ?
                  AND ptl.id IS NULL
                  AND brs.roster_status = 'ACTIVE'
                  AND brs.anonymized_at IS NULL
                  AND b.status IN ('CONFIRMED', 'ONGOING', 'COMPLETED')
                  AND op.status NOT IN ('COMPLETED', 'CANCELLED')
                GROUP BY op.id, b.id, sch.name, tp.name, b.desired_tour_date
                ORDER BY b.desired_tour_date ASC, MAX(brs.updated_at) DESC NULLS LAST
                LIMIT 50
                """,
                (rs, rowNum) -> new PendingActivityRow(
                        rs.getObject("operation_plan_id", UUID.class),
                        rs.getObject("booking_id", UUID.class),
                        rs.getString("school_name"),
                        rs.getString("tour_name"),
                        rs.getDate("tour_date") == null ? null : rs.getDate("tour_date").toLocalDate(),
                        rs.getString("parent_phone_masked"),
                        rs.getLong("pending_student_count"),
                        rs.getBoolean("link_allowed"),
                        rs.getString("blocking_reason")),
                today,
                today,
                profileId,
                emailHash);
    }

    // =========================================================================
    // Tour package preview
    // =========================================================================

    public record TourPackageRow(UUID tourPackageId, String tourName) {}

    public List<TourPackageRow> findTourPackageForBooking(UUID bookingId) {
        return jdbcTemplate.query("""
                SELECT b.tour_package_id, COALESCE(tp.name, 'Hoạt động trải nghiệm') AS tour_name
                FROM bookings b
                LEFT JOIN tour_packages tp ON tp.id = b.tour_package_id
                WHERE b.id = ?
                """,
                (rs, rowNum) -> new TourPackageRow(
                        rs.getObject("tour_package_id", UUID.class), rs.getString("tour_name")),
                bookingId);
    }

    public record DestinationRow(String name, double latitude, double longitude) {}

    public List<DestinationRow> findDestinationsForTourPackage(UUID tourPackageId) {
        return jdbcTemplate.query("""
                SELECT d.destination_name AS name, d.latitude, d.longitude
                FROM tour_package_itinerary_item item
                JOIN activity_templates activity ON activity.id = item.activity_id
                JOIN destinations d ON d.id = activity.destination_id
                WHERE item.tour_package_id = ?
                  AND d.latitude IS NOT NULL
                  AND d.longitude IS NOT NULL
                GROUP BY d.id, d.destination_name, d.latitude, d.longitude
                ORDER BY MIN(item.sort_order) ASC, MIN(item.day_no) ASC, MIN(item.time_of_day) ASC
                """,
                (rs, rowNum) -> new DestinationRow(
                        rs.getString("name"), rs.getDouble("latitude"), rs.getDouble("longitude")),
                tourPackageId);
    }

    // =========================================================================
    // Candidate lookup
    // =========================================================================

    public record CandidateRow(
            UUID rosterStudentId,
            UUID operationPlanId,
            UUID bookingId,
            LocalDate tourDate,
            String parentPhoneEncrypted,
            String parentPhoneMasked,
            String linkStatus) {}

    public Optional<CandidateRow> findCandidateByRosterStudent(UUID profileId, UUID rosterStudentId, String emailHash) {
        List<CandidateRow> rows = jdbcTemplate.query("""
                SELECT brs.id AS roster_student_id,
                       op.id AS operation_plan_id,
                       b.id AS booking_id,
                       b.desired_tour_date AS tour_date,
                       brs.parent_phone_encrypted,
                       brs.parent_phone_masked,
                       CASE
                           WHEN ptl.id IS NOT NULL THEN 'LINKED'
                           ELSE 'NOT_LINKED'
                       END AS link_status
                FROM booking_roster_students brs
                JOIN operation_plans op ON op.id = brs.operation_plan_id
                JOIN bookings b ON b.id = op.booking_id
                LEFT JOIN parent_links ptl
                       ON ptl.parent_profile_id = ?
                      AND ptl.operation_plan_id = op.id
                      AND ptl.roster_student_id = brs.id
                      AND ptl.status = 'ACTIVE'
                      AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
                WHERE brs.id = ?
                  AND brs.parent_email_hash = ?
                  AND brs.roster_status = 'ACTIVE'
                  AND brs.anonymized_at IS NULL
                  AND b.status IN ('CONFIRMED', 'ONGOING', 'COMPLETED')
                  AND op.status NOT IN ('COMPLETED', 'CANCELLED')
                ORDER BY b.desired_tour_date ASC, brs.updated_at DESC NULLS LAST
                LIMIT 1
                """,
                (rs, rowNum) -> new CandidateRow(
                        rs.getObject("roster_student_id", UUID.class),
                        rs.getObject("operation_plan_id", UUID.class),
                        rs.getObject("booking_id", UUID.class),
                        rs.getDate("tour_date") == null ? null : rs.getDate("tour_date").toLocalDate(),
                        rs.getString("parent_phone_encrypted"),
                        rs.getString("parent_phone_masked"),
                        rs.getString("link_status")),
                profileId,
                rosterStudentId,
                emailHash);
        return rows.stream().findFirst();
    }

    public Optional<CandidateRow> findCandidateByIdentity(UUID profileId, UUID operationPlanId,
                                                            String emailHash,
                                                            String identityNumberHash,
                                                            String fallbackKeyHash) {
        List<CandidateRow> rows = jdbcTemplate.query("""
                SELECT brs.id AS roster_student_id,
                       op.id AS operation_plan_id,
                       b.id AS booking_id,
                       b.desired_tour_date AS tour_date,
                       brs.parent_phone_encrypted,
                       brs.parent_phone_masked,
                       CASE
                           WHEN ptl.id IS NOT NULL THEN 'LINKED'
                           ELSE 'NOT_LINKED'
                       END AS link_status
                FROM booking_roster_students brs
                JOIN operation_plans op ON op.id = brs.operation_plan_id
                JOIN bookings b ON b.id = op.booking_id
                LEFT JOIN parent_links ptl
                       ON ptl.parent_profile_id = ?
                      AND ptl.operation_plan_id = op.id
                      AND ptl.roster_student_id = brs.id
                      AND ptl.status = 'ACTIVE'
                      AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
                WHERE op.id = ?
                  AND brs.parent_email_hash = ?
                  AND brs.roster_status = 'ACTIVE'
                  AND brs.anonymized_at IS NULL
                  AND b.status IN ('CONFIRMED', 'ONGOING', 'COMPLETED')
                  AND op.status NOT IN ('COMPLETED', 'CANCELLED')
                  AND (brs.identity_number_hash = ? OR brs.fallback_key_hash = ?)
                ORDER BY b.desired_tour_date ASC, brs.updated_at DESC NULLS LAST
                LIMIT 1
                """,
                (rs, rowNum) -> new CandidateRow(
                        rs.getObject("roster_student_id", UUID.class),
                        rs.getObject("operation_plan_id", UUID.class),
                        rs.getObject("booking_id", UUID.class),
                        rs.getDate("tour_date") == null ? null : rs.getDate("tour_date").toLocalDate(),
                        rs.getString("parent_phone_encrypted"),
                        rs.getString("parent_phone_masked"),
                        rs.getString("link_status")),
                profileId,
                operationPlanId,
                emailHash,
                identityNumberHash,
                fallbackKeyHash);
        return rows.stream().findFirst();
    }

    // =========================================================================
    // Operation plan scope
    // =========================================================================

    public record OperationPlanScopeRow(
            UUID bookingId, UUID schoolId, String schoolName, String schoolAddress, LocalDate tourDate) {}

    public Optional<OperationPlanScopeRow> findOperationPlanScope(UUID profileId, UUID operationPlanId, String emailHash) {
        List<OperationPlanScopeRow> rows = jdbcTemplate.query("""
                SELECT b.id AS booking_id,
                       brs.school_id,
                       sch.name AS school_name,
                       sch.address_line AS school_address,
                       b.desired_tour_date AS tour_date
                FROM operation_plans op
                JOIN bookings b ON b.id = op.booking_id
                JOIN booking_roster_students brs ON brs.operation_plan_id = op.id
                JOIN schools sch ON sch.id = brs.school_id
                LEFT JOIN parent_links ptl
                       ON ptl.parent_profile_id = ?
                      AND ptl.operation_plan_id = op.id
                      AND ptl.roster_student_id = brs.id
                      AND ptl.status = 'ACTIVE'
                      AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
                WHERE op.id = ?
                  AND brs.parent_email_hash = ?
                  AND ptl.id IS NULL
                  AND brs.roster_status = 'ACTIVE'
                  AND brs.anonymized_at IS NULL
                  AND b.status IN ('CONFIRMED', 'ONGOING', 'COMPLETED')
                  AND op.status NOT IN ('COMPLETED', 'CANCELLED')
                ORDER BY brs.updated_at DESC NULLS LAST
                LIMIT 1
                """,
                (rs, rowNum) -> new OperationPlanScopeRow(
                        rs.getObject("booking_id", UUID.class),
                        rs.getObject("school_id", UUID.class),
                        rs.getString("school_name"),
                        rs.getString("school_address"),
                        rs.getDate("tour_date") == null ? null : rs.getDate("tour_date").toLocalDate()),
                profileId,
                operationPlanId,
                emailHash);
        return rows.stream().findFirst();
    }

    // =========================================================================
    // Parent link upsert
    // =========================================================================

    /**
     * Attempts to activate an existing link by ID. Returns the number of rows updated (0 or 1).
     */
    public int updateParentLink(UUID linkId, String contactPhone, Timestamp expiresAt) {
        return jdbcTemplate.update("""
                UPDATE parent_links
                SET status = 'ACTIVE',
                    contact_phone = ?,
                    expires_at = ?,
                    revoked_at = NULL,
                    updated_at = now()
                WHERE id = ?
                """,
                contactPhone,
                expiresAt,
                linkId);
    }

    /** Inserts a new TRIP parent link row. */
    public void insertParentLink(UUID linkId, UUID parentProfileId, UUID operationPlanId,
                                  UUID rosterStudentId, String contactPhone, Timestamp expiresAt) {
        jdbcTemplate.update("""
                INSERT INTO parent_links
                    (id, parent_profile_id, operation_plan_id, roster_student_id, status, link_type,
                     contact_phone, linked_at, expires_at, created_at, updated_at)
                VALUES (?, ?, ?, ?, 'ACTIVE', 'TRIP', ?, now(), ?, now(), now())
                """,
                linkId,
                parentProfileId,
                operationPlanId,
                rosterStudentId,
                contactPhone,
                expiresAt);
    }

    /**
     * Activate by composite key (duplicate-key recovery path after INSERT conflict).
     */
    public void updateParentLinkByComposite(UUID parentProfileId, UUID operationPlanId,
                                             UUID rosterStudentId, String contactPhone, Timestamp expiresAt) {
        jdbcTemplate.update("""
                UPDATE parent_links
                SET status = 'ACTIVE',
                    contact_phone = ?,
                    expires_at = ?,
                    revoked_at = NULL,
                    updated_at = now()
                WHERE parent_profile_id = ?
                  AND operation_plan_id = ?
                  AND roster_student_id = ?
                  AND link_type = 'TRIP'
                  AND status = 'ACTIVE'
                """,
                contactPhone,
                expiresAt,
                parentProfileId,
                operationPlanId,
                rosterStudentId);
    }

    public Optional<UUID> findExistingLink(UUID parentProfileId, UUID operationPlanId, UUID rosterStudentId) {
        List<UUID> rows = jdbcTemplate.query("""
                SELECT id
                FROM parent_links
                WHERE parent_profile_id = ?
                  AND operation_plan_id = ?
                  AND roster_student_id = ?
                ORDER BY CASE WHEN status = 'ACTIVE' THEN 0 ELSE 1 END, updated_at DESC NULLS LAST
                LIMIT 1
                """,
                (rs, rowNum) -> rs.getObject("id", UUID.class),
                parentProfileId,
                operationPlanId,
                rosterStudentId);
        return rows.stream().findFirst();
    }

    public boolean activeLinkExists(UUID parentProfileId, UUID operationPlanId, UUID rosterStudentId) {
        Boolean active = jdbcTemplate.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM parent_links
                    WHERE parent_profile_id = ? AND operation_plan_id = ? AND roster_student_id = ?
                      AND link_type = 'TRIP' AND status = 'ACTIVE'
                      AND (expires_at IS NULL OR expires_at > now())
                )
                """, Boolean.class, parentProfileId, operationPlanId, rosterStudentId);
        return Boolean.TRUE.equals(active);
    }
}
