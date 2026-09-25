package com.ventourkids.features.parent.repository;

import com.ventourkids.features.parent.dto.ParentStudentSearchResponse;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * JDBC data access for {@code ParentChildService}. Owns every {@code JdbcTemplate} call the
 * service used to hand-roll so business logic (decryption, event publishing, DTO shaping) stays
 * in the service and raw SQL / row shaping stays here.
 *
 * <p>SQL is copied verbatim from the service; row types are exposed as public nested records so
 * the service can consume raw values without importing anything from this file.
 */
@Repository
public class ParentChildJdbcRepository {

    private final JdbcTemplate jdbcTemplate;

    public ParentChildJdbcRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    // -----------------------------------------------------------------------------------------
    // Row records
    // -----------------------------------------------------------------------------------------

    public record ParentLinkPrerequisiteRow(boolean hasParentProfile, boolean hasEmail) {
    }

    public record ParentContextRow(UUID parentProfileId, String email) {
    }

    public record ExistingLinkRow(UUID id, String status) {
    }

    public record TripLinkAccessRow(
            UUID linkId,
            UUID parentProfileId,
            UUID operationPlanId,
            UUID rosterStudentId,
            UUID studentId,
            UUID bookingId,
            UUID schoolId) {
    }

    public record ParentTripCandidateRow(
            UUID rosterStudentId,
            UUID studentId,
            UUID operationPlanId,
            UUID bookingId,
            UUID schoolId,
            String schoolName,
            String fullName,
            String className) {
    }

    public record SchoolRow(UUID id, String name) {
    }

    public record StudentRow(UUID id, UUID schoolId, String fullName, java.time.LocalDate dateOfBirth, String grade) {
    }

    /**
     * Raw child-profile row. Holds encrypted values verbatim so the service can decrypt via
     * {@code AesStringConverter} without the repository depending on encryption code.
     */
    public record ChildProfileRawRow(
            UUID rosterStudentId,
            UUID studentId,
            UUID operationPlanId,
            UUID bookingId,
            String tourName,
            java.time.LocalDate plannedDate,
            String tripLinkStatus,
            Instant tripLinkExpiresAt,
            String fullNameEncrypted,
            String dateOfBirthEncrypted,
            String maskedFullName,
            String className,
            String schoolName,
            String profileImageUrl,
            UUID profileImageDocumentMetadataId,
            String notesEncrypted,
            String medicalSeverity,
            String faceStatus,
            Instant faceEnrolledAt) {
    }

    // -----------------------------------------------------------------------------------------
    // Queries
    // -----------------------------------------------------------------------------------------

    public Optional<ParentLinkPrerequisiteRow> findLinkPrerequisites(UUID parentId) {
        List<ParentLinkPrerequisiteRow> rows = jdbcTemplate.query("""
                SELECT pp.id IS NOT NULL AS has_parent_profile,
                       a.email IS NOT NULL AND a.email <> '' AS has_email
                FROM accounts a
                LEFT JOIN user_profiles pp ON pp.account_id = a.id AND pp.role_type = 'PARENT'
                WHERE a.id = ?
                LIMIT 1
                """,
                (rs, rowNum) -> new ParentLinkPrerequisiteRow(
                        rs.getBoolean("has_parent_profile"),
                        rs.getBoolean("has_email")),
                parentId);
        return rows.stream().findFirst();
    }

    /**
     * Searches for children/students the parent may be able to link. The where-clause additions
     * (raw query / student id / name filters) are built by the caller because they depend on
     * business logic that decides which filters apply.
     */
    public List<ParentStudentSearchResponse> searchChildrenAvailableForLinking(
            String additionalWhereClause,
            List<Object> args) {
        return jdbcTemplate.query("""
                SELECT brs.id AS roster_student_id,
                       brs.id AS student_id,
                       op.id AS operation_plan_id,
                       b.id AS booking_id,
                       brs.student_code_hash AS student_code,
                       COALESCE(brs.full_name_masked, 'Student ' || brs.row_number) AS full_name,
                       NULL::date AS date_of_birth,
                       brs.school_id,
                       sch.name AS school_name,
                       brs.class_name,
                       COALESCE(tp.name, 'Hoạt động trải nghiệm') AS tour_name,
                       b.desired_tour_date AS planned_date,
                       EXISTS (
                           SELECT 1
                           FROM parent_links ptl
                           WHERE ptl.parent_profile_id = ?
                             AND ptl.roster_student_id = brs.id
                             AND ptl.operation_plan_id = op.id
                             AND ptl.link_type = 'TRIP'
                             AND ptl.status = 'ACTIVE'
                             AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
                       ) AS already_linked
                FROM booking_roster_students brs
                JOIN schools sch ON sch.id = brs.school_id
                JOIN operation_plans op ON op.id = brs.operation_plan_id
                JOIN bookings b ON b.id = op.booking_id
                LEFT JOIN tour_packages tp ON tp.id = b.tour_package_id
                %s
                  AND brs.roster_status = 'ACTIVE'
                  AND b.status IN ('CONFIRMED', 'ONGOING', 'COMPLETED')
                  AND op.status NOT IN ('COMPLETED', 'CANCELLED')
                ORDER BY full_name ASC, brs.updated_at DESC NULLS LAST
                LIMIT ?
                """.formatted(additionalWhereClause),
                (rs, rowNum) -> new ParentStudentSearchResponse(
                        rs.getObject("roster_student_id", UUID.class),
                        rs.getObject("student_id", UUID.class),
                        rs.getObject("operation_plan_id", UUID.class),
                        rs.getObject("booking_id", UUID.class),
                        rs.getString("student_code"),
                        rs.getString("full_name"),
                        rs.getDate("date_of_birth") == null ? null : rs.getDate("date_of_birth").toLocalDate(),
                        rs.getObject("school_id", UUID.class),
                        rs.getString("school_name"),
                        rs.getString("class_name"),
                        rs.getString("tour_name"),
                        rs.getDate("planned_date") == null ? null : rs.getDate("planned_date").toLocalDate(),
                        rs.getBoolean("already_linked")),
                args.toArray());
    }

    public void updateActiveChildLinkDetails(
            UUID linkId,
            String guardianName,
            String relationship,
            String phone,
            String note) {
        jdbcTemplate.update("""
                UPDATE parent_links
                SET guardian_name = ?,
                    relationship = ?,
                    contact_phone = ?,
                    note = ?,
                    updated_at = now()
                WHERE id = ?
                """,
                guardianName,
                relationship,
                phone,
                note,
                linkId);
    }

    public Integer countActiveParentsForStudent(UUID studentId) {
        return jdbcTemplate.queryForObject("""
                SELECT count(*)
                FROM parent_links
                WHERE student_id = ? AND link_status = 'ACTIVE' AND link_type = 'CHILD'
                """,
                Integer.class,
                studentId);
    }

    public void reactivateChildLink(
            UUID linkId,
            UUID schoolId,
            String guardianName,
            String relationship,
            String phone,
            String note) {
        jdbcTemplate.update("""
                UPDATE parent_links
                SET school_id = ?,
                    link_status = 'ACTIVE',
                    linked_at = now(),
                    revoked_at = NULL,
                    revoked_reason = NULL,
                    guardian_name = ?,
                    relationship = ?,
                    contact_phone = ?,
                    note = ?,
                    updated_at = now()
                WHERE id = ?
                """,
                schoolId,
                guardianName,
                relationship,
                phone,
                note,
                linkId);
    }

    public void insertChildLink(
            UUID linkId,
            UUID parentUserId,
            UUID studentId,
            UUID schoolId,
            String guardianName,
            String relationship,
            String phone,
            String note) {
        jdbcTemplate.update("""
                INSERT INTO parent_links
                    (id, link_type, parent_user_id, student_id, school_id, link_status, linked_at,
                     guardian_name, relationship, contact_phone, note,
                     created_at, updated_at)
                VALUES (?, 'CHILD', ?, ?, ?, 'ACTIVE', now(), ?, ?, ?, ?, now(), now())
                """,
                linkId,
                parentUserId,
                studentId,
                schoolId,
                guardianName,
                relationship,
                phone,
                note);
    }

    public Optional<ExistingLinkRow> findParentChildLink(UUID parentId, UUID studentId) {
        try {
            return Optional.ofNullable(jdbcTemplate.queryForObject("""
                    SELECT id, link_status
                    FROM parent_links
                    WHERE parent_user_id = ? AND student_id = ? AND link_type = 'CHILD'
                    """,
                    (rs, rowNum) -> new ExistingLinkRow(
                            rs.getObject("id", UUID.class),
                            rs.getString("link_status")),
                    parentId,
                    studentId));
        } catch (EmptyResultDataAccessException exception) {
            return Optional.empty();
        }
    }

    public Optional<ChildProfileRawRow> findChildProfileByLinkId(UUID linkId, String faceStatusExpression) {
        try {
            return Optional.ofNullable(jdbcTemplate.queryForObject("""
                    SELECT brs.id AS roster_student_id,
                           brs.id AS student_id,
                           op.id AS operation_plan_id,
                           b.id AS booking_id,
                           COALESCE(tp.name, 'Hoạt động trải nghiệm') AS tour_name,
                           b.desired_tour_date AS planned_date,
                           ptl.status AS trip_link_status,
                           ptl.expires_at AS trip_link_expires_at,
                           brs.full_name_encrypted,
                           brs.date_of_birth_encrypted,
                           COALESCE(brs.full_name_masked, 'Student ' || brs.row_number) AS masked_full_name,
                           brs.class_name,
                           sch.name AS school_name,
                           brs.profile_image_url,
                           brs.profile_image_document_metadata_id,
                           rsm.food_allergies_encrypted AS notes_encrypted,
                           COALESCE(rsm.severity, 'NONE') AS medical_severity,
                           """ + faceStatusExpression + """
                           AS face_status,
                           COALESCE((
                               SELECT max(fe.created_at)
                               FROM face_embedding fe
                               WHERE fe.roster_student_id = brs.id
                                 AND fe.status = 'ACTIVE'
                                 AND fe.is_primary = true
                           ), brs.profile_image_uploaded_at) AS face_enrolled_at
                    FROM booking_roster_students brs
                    JOIN parent_links ptl ON ptl.roster_student_id = brs.id
                    JOIN operation_plans op ON op.id = ptl.operation_plan_id
                    JOIN bookings b ON b.id = op.booking_id
                    JOIN schools sch ON sch.id = brs.school_id
                    LEFT JOIN roster_student_medical rsm ON rsm.roster_student_id = brs.id
                    LEFT JOIN tour_packages tp ON tp.id = b.tour_package_id
                    WHERE ptl.id = ?
                      AND brs.roster_status = 'ACTIVE'
                    ORDER BY brs.updated_at DESC NULLS LAST
                    LIMIT 1
                    """,
                    (rs, rowNum) -> mapChildProfile(rs),
                    linkId));
        } catch (EmptyResultDataAccessException exception) {
            return Optional.empty();
        }
    }

    public List<ChildProfileRawRow> findLinkedChildren(
            UUID parentProfileId,
            UUID parentAccountId,
            String faceStatusExpression) {
        return jdbcTemplate.query("""
                SELECT brs.id AS roster_student_id,
                       brs.id AS student_id,
                       op.id AS operation_plan_id,
                       b.id AS booking_id,
                       COALESCE(tp.name, 'Hoạt động trải nghiệm') AS tour_name,
                       b.desired_tour_date AS planned_date,
                       ptl.status AS trip_link_status,
                       ptl.expires_at AS trip_link_expires_at,
                       brs.full_name_encrypted,
                       brs.date_of_birth_encrypted,
                       COALESCE(brs.full_name_masked, 'Student ' || brs.row_number) AS masked_full_name,
                       brs.class_name,
                       sch.name AS school_name,
                       brs.profile_image_url,
                       brs.profile_image_document_metadata_id,
                       rsm.food_allergies_encrypted AS notes_encrypted,
                           COALESCE(rsm.severity, 'NONE') AS medical_severity,
                       """ + faceStatusExpression + """
                       AS face_status,
                       COALESCE((
                           SELECT max(fe.created_at)
                           FROM face_embedding fe
                           WHERE fe.roster_student_id = brs.id
                             AND fe.status = 'ACTIVE'
                             AND fe.is_primary = true
                       ), brs.profile_image_uploaded_at) AS face_enrolled_at
                FROM parent_links ptl
                JOIN booking_roster_students brs ON brs.id = ptl.roster_student_id
                JOIN operation_plans op ON op.id = ptl.operation_plan_id
                JOIN bookings b ON b.id = op.booking_id
                JOIN schools sch ON sch.id = brs.school_id
                LEFT JOIN roster_student_medical rsm ON rsm.roster_student_id = brs.id
                LEFT JOIN tour_packages tp ON tp.id = b.tour_package_id
                WHERE (ptl.parent_profile_id = ? OR ptl.parent_user_id = ?)
                  AND ptl.link_type = 'TRIP'
                  AND ptl.status = 'ACTIVE'
                  AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
                  AND brs.roster_status = 'ACTIVE'
                ORDER BY brs.full_name_masked ASC, brs.updated_at DESC NULLS LAST
                """,
                (rs, rowNum) -> mapChildProfile(rs),
                parentProfileId,
                parentAccountId);
    }

    private ChildProfileRawRow mapChildProfile(ResultSet rs) throws SQLException {
        Timestamp expiresAt = rs.getTimestamp("trip_link_expires_at");
        Timestamp faceEnrolledAt = rs.getTimestamp("face_enrolled_at");
        return new ChildProfileRawRow(
                rs.getObject("roster_student_id", UUID.class),
                rs.getObject("student_id", UUID.class),
                rs.getObject("operation_plan_id", UUID.class),
                rs.getObject("booking_id", UUID.class),
                rs.getString("tour_name"),
                rs.getDate("planned_date") == null ? null : rs.getDate("planned_date").toLocalDate(),
                rs.getString("trip_link_status"),
                expiresAt == null ? null : expiresAt.toInstant(),
                rs.getString("full_name_encrypted"),
                rs.getString("date_of_birth_encrypted"),
                rs.getString("masked_full_name"),
                rs.getString("class_name"),
                rs.getString("school_name"),
                rs.getString("profile_image_url"),
                rs.getObject("profile_image_document_metadata_id", UUID.class),
                rs.getString("notes_encrypted"),
                rs.getString("medical_severity"),
                rs.getString("face_status"),
                faceEnrolledAt == null ? null : faceEnrolledAt.toInstant());
    }

    public void insertFaceSampleSubmission(
            UUID submissionId,
            UUID parentId,
            UUID studentId,
            String imageUrl,
            Timestamp capturedAt) {
        jdbcTemplate.update("""
                INSERT INTO face_sample_submissions
                    (id, parent_user_id, student_id, image_url, captured_at, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, 'ENROLLING', now(), now())
                """,
                submissionId,
                parentId,
                studentId,
                imageUrl,
                capturedAt);
    }

    public List<Map<String, Object>> findCurrentTourForLink(UUID linkId) {
        return jdbcTemplate.queryForList("""
                SELECT op.id AS tour_id,
                       COALESCE(tp.name, 'Hoạt động trải nghiệm') AS tour_name,
                       op.status AS plan_status,
                       b.status AS booking_status,
                       b.desired_tour_date AS planned_date,
                       ptl.status AS trip_link_status,
                       ptl.id AS link_id,
                       ovr.operation_vehicle_id AS operation_vehicle_id,
                       b.expected_student_count AS roster_count,
                       CASE
                         WHEN op.status = 'IN_PROGRESS' THEN 'live'
                         WHEN op.status IN ('COMPLETED', 'CANCELLED') THEN 'past'
                         ELSE 'upcoming'
                       END AS tour_bucket
                FROM parent_links ptl
                JOIN operation_plans op ON op.id = ptl.operation_plan_id
                JOIN bookings b ON b.id = op.booking_id
                LEFT JOIN tour_packages tp ON tp.id = b.tour_package_id
                LEFT JOIN LATERAL (
                    SELECT ovr.operation_vehicle_id
                    FROM operation_vehicle_rosters ovr
                    WHERE ovr.roster_student_id = ptl.roster_student_id
                      AND ovr.active = true
                    ORDER BY ovr.assigned_at DESC NULLS LAST
                    LIMIT 1
                ) ovr ON true
                WHERE ptl.id = ?
                  AND ptl.status = 'ACTIVE'
                  AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
                  AND op.status NOT IN ('COMPLETED', 'CANCELLED')
                ORDER BY b.desired_tour_date ASC
                LIMIT 1
                """,
                linkId);
    }

    public List<Map<String, Object>> listChildTours(
            UUID parentProfileId,
            UUID rosterStudentId,
            Integer year) {
        String yearFilter = year == null ? "" : " AND EXTRACT(YEAR FROM b.desired_tour_date) = ? ";
        Object[] args = year == null
                ? new Object[]{parentProfileId, rosterStudentId, rosterStudentId}
                : new Object[]{parentProfileId, rosterStudentId, rosterStudentId, year};
        return jdbcTemplate.queryForList("""
                SELECT op.id AS tour_id,
                       COALESCE(tp.name, 'Hoạt động trải nghiệm') AS tour_name,
                       op.status AS plan_status,
                       b.status AS booking_status,
                       b.desired_tour_date AS planned_date,
                       b.desired_tour_date AS date,
                       ptl.status AS trip_link_status,
                       ptl.id AS link_id,
                       op.updated_at AS completed_at,
                       CASE
                         WHEN op.status = 'IN_PROGRESS'
                              AND ptl.status = 'ACTIVE'
                              AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
                           THEN 'live'
                         WHEN op.status NOT IN ('COMPLETED', 'CANCELLED')
                              AND ptl.status = 'ACTIVE'
                              AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
                           THEN 'upcoming'
                         ELSE 'past'
                       END AS tour_bucket
                FROM parent_links ptl
                JOIN operation_plans op ON op.id = ptl.operation_plan_id
                JOIN bookings b ON b.id = op.booking_id
                LEFT JOIN tour_packages tp ON tp.id = b.tour_package_id
                WHERE ptl.parent_profile_id = ?
                  AND (
                        ptl.roster_student_id = ?
                     OR ptl.roster_student_id IN (
                            SELECT peer.id
                            FROM booking_roster_students selected
                            JOIN booking_roster_students peer
                              ON peer.parent_email_hash = selected.parent_email_hash
                             AND peer.full_name_masked = selected.full_name_masked
                            WHERE selected.id = ?
                              AND selected.parent_email_hash IS NOT NULL
                              AND selected.full_name_masked IS NOT NULL
                        )
                  )
                  AND (
                        (
                          ptl.status = 'ACTIVE'
                          AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
                          AND op.status NOT IN ('COMPLETED', 'CANCELLED')
                        )
                     OR (ptl.status = 'EXPIRED' OR b.status = 'COMPLETED' OR op.status = 'COMPLETED')
                  )
                %s
                ORDER BY b.desired_tour_date DESC NULLS LAST, op.updated_at DESC
                """.formatted(yearFilter),
                args);
    }

    public List<Map<String, Object>> getTourHistory(
            UUID parentProfileId,
            UUID rosterStudentId,
            Integer year,
            String attendanceStudentColumn) {
        String yearFilter = year == null ? "" : " AND EXTRACT(YEAR FROM b.desired_tour_date) = ? ";
        Object[] args = year == null
                ? new Object[]{parentProfileId, rosterStudentId, rosterStudentId}
                : new Object[]{parentProfileId, rosterStudentId, rosterStudentId, year};
        return jdbcTemplate.queryForList("""
                SELECT DISTINCT ON (op.id)
                       op.id AS tour_id,
                       COALESCE(tp.name, 'Hoạt động trải nghiệm') AS tour_name,
                       b.desired_tour_date AS date,
                       COALESCE((
                           SELECT ar.final_status
                           FROM attendance_sessions ats
                           JOIN attendance_records ar
                             ON ar.session_id = ats.id
                            AND ar.%s = brs.id
                           WHERE ats.tour_id = op.id
                           ORDER BY ats.created_at DESC NULLS LAST
                           LIMIT 1
                       ), 'PENDING') AS attendance_status,
                       COALESCE(media_counts.media_count, 0) AS media_count,
                       0 AS incident_count,
                       op.status AS plan_status,
                       op.updated_at AS completed_at
                FROM parent_links ptl
                JOIN booking_roster_students brs ON brs.id = ptl.roster_student_id
                JOIN operation_plans op ON op.id = ptl.operation_plan_id
                JOIN bookings b ON b.id = op.booking_id
                LEFT JOIN tour_packages tp ON tp.id = b.tour_package_id
                LEFT JOIN LATERAL (
                    SELECT count(*) AS media_count
                    FROM tour_media tm
                    WHERE tm.tour_id = op.id
                      AND tm.status = 'APPROVED'
                      AND EXISTS (
                          SELECT 1
                          FROM media_face_matches mfm
                          WHERE mfm.media_id = tm.id
                            AND mfm.student_id = brs.id
                      )
                ) media_counts ON true
                WHERE ptl.parent_profile_id = ?
                  AND (
                        ptl.roster_student_id = ?
                     OR ptl.roster_student_id IN (
                            SELECT peer.id
                            FROM booking_roster_students selected
                            JOIN booking_roster_students peer
                              ON peer.parent_email_hash = selected.parent_email_hash
                             AND peer.full_name_masked = selected.full_name_masked
                            WHERE selected.id = ?
                              AND selected.parent_email_hash IS NOT NULL
                              AND selected.full_name_masked IS NOT NULL
                        )
                  )
                  AND (ptl.status = 'EXPIRED' OR b.status = 'COMPLETED' OR op.status = 'COMPLETED')
                %s
                ORDER BY op.id, b.desired_tour_date DESC NULLS LAST
                """.formatted(attendanceStudentColumn, yearFilter),
                args);
    }

    public List<Map<String, Object>> findApprovedMedia(
            UUID studentId,
            String normalizedStudentName,
            UUID tourId,
            UUID parentProfileId,
            UUID rosterStudentId,
            int mediaRetentionDays,
            int size,
            int offset) {
        return jdbcTemplate.queryForList("""
                SELECT tm.id AS media_id,
                       tm.document_metadata_id,
                       concat(lower(dm.storage_provider), '://', dm.bucket_name, '/', dm.object_key) AS file_url,
                       concat(lower(dm.storage_provider), '://', dm.bucket_name, '/', dm.object_key) AS thumbnail_url,
                       tm.caption,
                       tm.captured_at AS taken_at,
                       COALESCE(best_match.student_display_name, brs.full_name_masked, 'Student') AS student_name
                FROM tour_media tm
                JOIN document_metadata dm ON dm.id = tm.document_metadata_id
                LEFT JOIN booking_roster_students brs ON brs.id = ?::uuid
                LEFT JOIN LATERAL (
                    SELECT mfm.student_display_name
                    FROM media_face_matches mfm
                    WHERE mfm.media_id = tm.id
                      AND mfm.student_id = ?::uuid
                    ORDER BY mfm.confidence DESC NULLS LAST
                    LIMIT 1
                ) best_match ON true
                WHERE EXISTS (
                      SELECT 1
                      FROM media_face_matches mfm
                      WHERE mfm.media_id = tm.id
                        AND mfm.student_id = ?
                        AND (
                            ?::text IS NULL
                            OR lower(COALESCE(mfm.student_display_name, '')) LIKE concat('%', ?::text, '%')
                            OR lower(COALESCE(brs.full_name_masked, '')) LIKE concat('%', ?::text, '%')
                        )
                  )
                  AND tm.status = 'APPROVED'
                  AND (?::uuid IS NULL OR tm.tour_id = ?::uuid)
                  AND EXISTS (
                      SELECT 1
                      FROM parent_links ptl
                      JOIN operation_plans op ON op.id = ptl.operation_plan_id
                      WHERE ptl.parent_profile_id = ?
                        AND ptl.roster_student_id = ?
                        AND ptl.operation_plan_id = tm.tour_id
                        AND (
                            (
                                ptl.status = 'ACTIVE'
                                AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
                                AND op.status NOT IN ('COMPLETED', 'CANCELLED')
                            )
                            OR (
                                ptl.status IN ('ACTIVE', 'EXPIRED')
                                AND op.status = 'COMPLETED'
                                AND op.updated_at > now() - (? * interval '1 day')
                            )
                        )
                  )
                ORDER BY tm.captured_at DESC NULLS LAST, tm.created_at DESC
                LIMIT ? OFFSET ?
                """,
                studentId,
                studentId,
                studentId,
                normalizedStudentName,
                normalizedStudentName,
                normalizedStudentName,
                tourId,
                tourId,
                parentProfileId,
                rosterStudentId,
                mediaRetentionDays,
                size,
                offset);
    }

    public Integer countApprovedMedia(
            UUID studentId,
            String normalizedStudentName,
            UUID tourId,
            UUID parentProfileId,
            UUID rosterStudentId,
            int mediaRetentionDays) {
        return jdbcTemplate.queryForObject("""
                SELECT count(*)
                FROM tour_media tm
                WHERE EXISTS (
                      SELECT 1
                      FROM media_face_matches mfm
                      LEFT JOIN booking_roster_students brs ON brs.id = ?::uuid
                      WHERE mfm.media_id = tm.id
                        AND mfm.student_id = ?
                        AND (
                            ?::text IS NULL
                            OR lower(COALESCE(mfm.student_display_name, '')) LIKE concat('%', ?::text, '%')
                            OR lower(COALESCE(brs.full_name_masked, '')) LIKE concat('%', ?::text, '%')
                        )
                  )
                  AND tm.status = 'APPROVED'
                  AND (?::uuid IS NULL OR tm.tour_id = ?::uuid)
                  AND EXISTS (
                      SELECT 1
                      FROM parent_links ptl
                      JOIN operation_plans op ON op.id = ptl.operation_plan_id
                      WHERE ptl.parent_profile_id = ?
                        AND ptl.roster_student_id = ?
                        AND ptl.operation_plan_id = tm.tour_id
                        AND (
                            (
                                ptl.status = 'ACTIVE'
                                AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
                                AND op.status NOT IN ('COMPLETED', 'CANCELLED')
                            )
                            OR (
                                ptl.status IN ('ACTIVE', 'EXPIRED')
                                AND op.status = 'COMPLETED'
                                AND op.updated_at > now() - (? * interval '1 day')
                            )
                        )
                  )
                """,
                Integer.class,
                studentId,
                studentId,
                normalizedStudentName,
                normalizedStudentName,
                normalizedStudentName,
                tourId,
                tourId,
                parentProfileId,
                rosterStudentId,
                mediaRetentionDays);
    }

    public Optional<SchoolRow> findSchoolByCode(String schoolCode) {
        try {
            return Optional.ofNullable(jdbcTemplate.queryForObject("""
                    SELECT id, name
                    FROM schools
                    WHERE lower(coalesce(school_code, '')) = lower(?)
                       OR id::text = ?
                       OR lower(name) = lower(?)
                    LIMIT 1
                    """,
                    (rs, rowNum) -> new SchoolRow(rs.getObject("id", UUID.class), rs.getString("name")),
                    schoolCode,
                    schoolCode,
                    schoolCode));
        } catch (EmptyResultDataAccessException exception) {
            return Optional.empty();
        }
    }

    public List<StudentRow> findVerifiedStudentsByCode(UUID schoolId, String studentCode) {
        return jdbcTemplate.query("""
                SELECT brs.id AS id,
                       COALESCE(brs.full_name_masked, 'Student ' || brs.row_number) AS full_name,
                       brs.school_id,
                       NULL::date AS date_of_birth,
                       brs.class_name AS grade
                FROM booking_roster_students brs
                WHERE brs.school_id = ?
                  AND lower(coalesce(brs.student_code_hash, '')) = lower(?)
                  AND brs.roster_status = 'ACTIVE'
                ORDER BY brs.updated_at DESC NULLS LAST
                """,
                (rs, rowNum) -> new StudentRow(
                        rs.getObject("id", UUID.class),
                        rs.getObject("school_id", UUID.class),
                        rs.getString("full_name"),
                        rs.getDate("date_of_birth") == null ? null : rs.getDate("date_of_birth").toLocalDate(),
                        rs.getString("grade")),
                schoolId,
                studentCode);
    }

    public Optional<StudentRow> findStudentByIdAndSchool(UUID schoolId, UUID studentId) {
        try {
            return Optional.ofNullable(jdbcTemplate.queryForObject("""
                    SELECT brs.id AS id,
                           COALESCE(brs.full_name_masked, 'Student ' || brs.row_number) AS full_name,
                           brs.school_id,
                           NULL::date AS date_of_birth,
                           brs.class_name AS grade
                    FROM booking_roster_students brs
                    WHERE brs.school_id = ?
                      AND brs.id = ?
                      AND brs.roster_status = 'ACTIVE'
                    ORDER BY brs.updated_at DESC NULLS LAST
                    LIMIT 1
                    """,
                    (rs, rowNum) -> new StudentRow(
                            rs.getObject("id", UUID.class),
                            rs.getObject("school_id", UUID.class),
                            rs.getString("full_name"),
                            rs.getDate("date_of_birth") == null ? null : rs.getDate("date_of_birth").toLocalDate(),
                            rs.getString("grade")),
                    schoolId,
                    studentId));
        } catch (EmptyResultDataAccessException exception) {
            return Optional.empty();
        }
    }

    public Optional<StudentRow> findStudentById(UUID studentId) {
        try {
            return Optional.ofNullable(jdbcTemplate.queryForObject("""
                    SELECT brs.id AS id,
                           COALESCE(brs.full_name_masked, 'Student ' || brs.row_number) AS full_name,
                           brs.school_id,
                           NULL::date AS date_of_birth,
                           brs.class_name AS grade
                    FROM booking_roster_students brs
                    WHERE brs.id = ?
                      AND brs.roster_status = 'ACTIVE'
                    ORDER BY brs.updated_at DESC NULLS LAST
                    LIMIT 1
                    """,
                    (rs, rowNum) -> new StudentRow(
                            rs.getObject("id", UUID.class),
                            rs.getObject("school_id", UUID.class),
                            rs.getString("full_name"),
                            rs.getDate("date_of_birth") == null ? null : rs.getDate("date_of_birth").toLocalDate(),
                            rs.getString("grade")),
                    studentId));
        } catch (EmptyResultDataAccessException exception) {
            return Optional.empty();
        }
    }

    public Optional<ParentStudentSearchResponse> findStudentSearchRow(UUID parentId, UUID studentId) {
        List<ParentStudentSearchResponse> rows = jdbcTemplate.query("""
                SELECT brs.id AS student_id,
                       brs.student_code_hash AS student_code,
                       COALESCE(brs.full_name_masked, 'Student ' || brs.row_number) AS full_name,
                       NULL::date AS date_of_birth,
                       brs.school_id,
                       sch.name AS school_name,
                       brs.class_name,
                       EXISTS (
                           SELECT 1
                           FROM parent_links pcl
                           WHERE pcl.parent_user_id = ?
                             AND pcl.student_id = brs.id
                             AND pcl.link_status = 'ACTIVE'
                             AND pcl.link_type = 'CHILD'
                       ) AS linked
                FROM booking_roster_students brs
                JOIN schools sch ON sch.id = brs.school_id
                WHERE brs.id = ?
                  AND brs.roster_status = 'ACTIVE'
                ORDER BY brs.updated_at DESC NULLS LAST
                LIMIT 1
                """,
                (rs, rowNum) -> new ParentStudentSearchResponse(
                        rs.getObject("student_id", UUID.class),
                        rs.getObject("student_id", UUID.class),
                        null,
                        null,
                        rs.getString("student_code"),
                        rs.getString("full_name"),
                        rs.getDate("date_of_birth") == null ? null : rs.getDate("date_of_birth").toLocalDate(),
                        rs.getObject("school_id", UUID.class),
                        rs.getString("school_name"),
                        rs.getString("class_name"),
                        null,
                        null,
                        rs.getBoolean("linked")),
                parentId,
                studentId);
        return rows.stream().findFirst();
    }

    public Optional<ParentContextRow> findParentContext(UUID accountId) {
        try {
            return Optional.ofNullable(jdbcTemplate.queryForObject("""
                    SELECT pp.id AS parent_profile_id,
                           a.email
                    FROM user_profiles pp
                    JOIN accounts a ON a.id = pp.account_id
                    WHERE pp.account_id = ? AND pp.role_type = 'PARENT'
                    """,
                    (rs, rowNum) -> new ParentContextRow(
                            rs.getObject("parent_profile_id", UUID.class),
                            rs.getString("email")),
                    accountId));
        } catch (EmptyResultDataAccessException exception) {
            return Optional.empty();
        }
    }

    public Optional<ParentTripCandidateRow> findLinkableTripCandidate(
            String emailHash,
            UUID operationPlanId,
            UUID rosterStudentId) {
        List<Object> args = new ArrayList<>();
        args.add(emailHash);
        String filter = "";
        if (operationPlanId != null) {
            filter += " AND op.id = ? ";
            args.add(operationPlanId);
        }
        if (rosterStudentId != null) {
            filter += " AND (brs.id = ? OR brs.id = ?) ";
            args.add(rosterStudentId);
            args.add(rosterStudentId);
        }
        List<ParentTripCandidateRow> rows = jdbcTemplate.query("""
                SELECT brs.id AS roster_student_id,
                       brs.id AS student_id,
                       op.id AS operation_plan_id,
                       b.id AS booking_id,
                       brs.school_id,
                       sch.name AS school_name,
                       COALESCE(brs.full_name_masked, 'Student ' || brs.row_number) AS full_name,
                       brs.class_name
                FROM booking_roster_students brs
                JOIN schools sch ON sch.id = brs.school_id
                JOIN operation_plans op ON op.id = brs.operation_plan_id
                JOIN bookings b ON b.id = op.booking_id
                WHERE brs.parent_email_hash = ?
                  AND brs.roster_status = 'ACTIVE'
                  AND b.status IN ('CONFIRMED', 'ONGOING', 'COMPLETED')
                  AND op.status NOT IN ('COMPLETED', 'CANCELLED')
                %s
                ORDER BY b.desired_tour_date ASC, brs.updated_at DESC NULLS LAST
                LIMIT 1
                """.formatted(filter),
                (rs, rowNum) -> new ParentTripCandidateRow(
                        rs.getObject("roster_student_id", UUID.class),
                        rs.getObject("student_id", UUID.class),
                        rs.getObject("operation_plan_id", UUID.class),
                        rs.getObject("booking_id", UUID.class),
                        rs.getObject("school_id", UUID.class),
                        rs.getString("school_name"),
                        rs.getString("full_name"),
                        rs.getString("class_name")),
                args.toArray());
        return rows.stream().findFirst();
    }

    public Optional<ExistingLinkRow> findParentTripLink(
            UUID parentProfileId,
            UUID operationPlanId,
            UUID rosterStudentId) {
        List<ExistingLinkRow> rows = jdbcTemplate.query("""
                SELECT id, status
                FROM parent_links
                WHERE parent_profile_id = ?
                  AND operation_plan_id = ?
                  AND roster_student_id = ?
                ORDER BY CASE WHEN status = 'ACTIVE' THEN 0 ELSE 1 END, updated_at DESC NULLS LAST
                LIMIT 1
                """,
                (rs, rowNum) -> new ExistingLinkRow(
                        rs.getObject("id", UUID.class),
                        rs.getString("status")),
                parentProfileId,
                operationPlanId,
                rosterStudentId);
        return rows.stream().findFirst();
    }

    public Optional<TripLinkAccessRow> findActiveTripLink(UUID parentProfileId, UUID rosterStudentId) {
        List<TripLinkAccessRow> rows = jdbcTemplate.query("""
                SELECT ptl.id AS link_id,
                       ptl.parent_profile_id,
                       ptl.operation_plan_id,
                       ptl.roster_student_id,
                       brs.id AS student_id,
                       op.booking_id,
                       brs.school_id
                FROM parent_links ptl
                JOIN booking_roster_students brs ON brs.id = ptl.roster_student_id
                JOIN operation_plans op ON op.id = ptl.operation_plan_id
                JOIN bookings b ON b.id = op.booking_id
                WHERE ptl.parent_profile_id = ?
                  AND ptl.roster_student_id = ?
                  AND ptl.status = 'ACTIVE'
                  AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
                  AND brs.roster_status = 'ACTIVE'
                  AND op.status NOT IN ('COMPLETED', 'CANCELLED')
                ORDER BY CASE WHEN op.status = 'IN_PROGRESS' THEN 0 ELSE 1 END,
                         b.desired_tour_date ASC NULLS LAST
                LIMIT 1
                """,
                (rs, rowNum) -> mapTripLinkAccess(rs),
                parentProfileId,
                rosterStudentId);
        return rows.stream().findFirst();
    }

    public Optional<TripLinkAccessRow> findActiveTripLinkForTour(
            UUID parentProfileId,
            UUID rosterStudentId,
            UUID tourId) {
        List<TripLinkAccessRow> rows = jdbcTemplate.query("""
                SELECT ptl.id AS link_id,
                       ptl.parent_profile_id,
                       ptl.operation_plan_id,
                       ptl.roster_student_id,
                       brs.id AS student_id,
                       op.booking_id,
                       brs.school_id
                FROM parent_links ptl
                JOIN booking_roster_students brs ON brs.id = ptl.roster_student_id
                JOIN operation_plans op ON op.id = ptl.operation_plan_id
                WHERE ptl.parent_profile_id = ?
                  AND ptl.roster_student_id = ?
                  AND ptl.operation_plan_id = ?
                  AND ptl.status = 'ACTIVE'
                  AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
                  AND brs.roster_status = 'ACTIVE'
                  AND op.status NOT IN ('COMPLETED', 'CANCELLED')
                LIMIT 1
                """,
                (rs, rowNum) -> mapTripLinkAccess(rs),
                parentProfileId,
                rosterStudentId,
                tourId);
        return rows.stream().findFirst();
    }

    public Integer countActiveTripLinksForStudent(UUID parentProfileId, UUID rosterStudentId) {
        return jdbcTemplate.queryForObject("""
                SELECT count(*)
                FROM parent_links
                WHERE parent_profile_id = ?
                  AND roster_student_id = ?
                  AND status = 'ACTIVE'
                  AND (expires_at IS NULL OR expires_at > now())
                """,
                Integer.class,
                parentProfileId,
                rosterStudentId);
    }

    public Optional<TripLinkAccessRow> findTripLinkForMediaAccess(
            UUID parentProfileId,
            UUID rosterStudentId,
            int mediaRetentionDays) {
        List<TripLinkAccessRow> rows = jdbcTemplate.query("""
                SELECT ptl.id AS link_id,
                       ptl.parent_profile_id,
                       ptl.operation_plan_id,
                       ptl.roster_student_id,
                       brs.id AS student_id,
                       op.booking_id,
                       brs.school_id
                FROM parent_links ptl
                JOIN booking_roster_students brs ON brs.id = ptl.roster_student_id
                JOIN operation_plans op ON op.id = ptl.operation_plan_id
                WHERE ptl.parent_profile_id = ?
                  AND ptl.roster_student_id = ?
                  AND (
                      (
                          ptl.status = 'ACTIVE'
                          AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
                          AND brs.roster_status = 'ACTIVE'
                          AND op.status NOT IN ('COMPLETED', 'CANCELLED')
                      )
                      OR (
                          ptl.status IN ('ACTIVE', 'EXPIRED')
                          AND op.status = 'COMPLETED'
                          AND op.updated_at > now() - (? * interval '1 day')
                      )
                  )
                ORDER BY CASE WHEN op.status = 'COMPLETED' THEN 1 ELSE 0 END, op.updated_at DESC
                LIMIT 1
                """,
                (rs, rowNum) -> mapTripLinkAccess(rs),
                parentProfileId,
                rosterStudentId,
                mediaRetentionDays);
        return rows.stream().findFirst();
    }

    private TripLinkAccessRow mapTripLinkAccess(ResultSet rs) throws SQLException {
        return new TripLinkAccessRow(
                rs.getObject("link_id", UUID.class),
                rs.getObject("parent_profile_id", UUID.class),
                rs.getObject("operation_plan_id", UUID.class),
                rs.getObject("roster_student_id", UUID.class),
                rs.getObject("student_id", UUID.class),
                rs.getObject("booking_id", UUID.class),
                rs.getObject("school_id", UUID.class));
    }

    public Integer countActiveChildLink(UUID parentId, UUID studentId) {
        return jdbcTemplate.queryForObject("""
                SELECT count(*)
                FROM parent_links
                WHERE parent_user_id = ?
                  AND student_id = ?
                  AND link_status = 'ACTIVE'
                  AND link_type = 'CHILD'
                """,
                Integer.class,
                parentId,
                studentId);
    }

    public Optional<String> findSchoolNameById(UUID schoolId) {
        try {
            return Optional.ofNullable(jdbcTemplate.queryForObject(
                    "SELECT name FROM schools WHERE id = ?", String.class, schoolId));
        } catch (EmptyResultDataAccessException exception) {
            return Optional.empty();
        }
    }

    public Optional<UUID> findSchoolIdForStudent(UUID studentId) {
        try {
            return Optional.ofNullable(jdbcTemplate.queryForObject("""
                    SELECT school_id
                    FROM booking_roster_students
                    WHERE COALESCE(student_id, id) = ?
                      AND roster_status = 'ACTIVE'
                    ORDER BY updated_at DESC NULLS LAST
                    LIMIT 1
                    """, UUID.class, studentId));
        } catch (EmptyResultDataAccessException exception) {
            return Optional.empty();
        }
    }

    public boolean hasColumn(String schema, String table, String column) {
        Boolean exists = jdbcTemplate.queryForObject("""
                SELECT EXISTS (
                    SELECT 1
                    FROM information_schema.columns
                    WHERE table_schema = ?
                      AND table_name = ?
                      AND column_name = ?
                )
                """,
                Boolean.class,
                schema,
                table,
                column);
        return Boolean.TRUE.equals(exists);
    }

    public boolean hasTable(String schema, String table) {
        Boolean exists = jdbcTemplate.queryForObject("""
                SELECT EXISTS (
                    SELECT 1
                    FROM information_schema.tables
                    WHERE table_schema = ?
                      AND table_name = ?
                )
                """,
                Boolean.class,
                schema,
                table);
        return Boolean.TRUE.equals(exists);
    }

    public void insertAuditLog(
            UUID auditId,
            String action,
            UUID actorAccountId,
            UUID targetId,
            String reason,
            String payloadJson) {
        jdbcTemplate.update("""
                INSERT INTO audit_logs
                    (id, domain, action, actor_account_id, target_id, target_type, reason, payload, created_at)
                VALUES (?, 'PARENT', ?, ?, ?, 'ROSTER_STUDENT', ?, ?::jsonb, now())
                """,
                auditId,
                action,
                actorAccountId,
                targetId,
                reason,
                payloadJson);
    }
}
