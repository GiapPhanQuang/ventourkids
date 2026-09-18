package com.ventourkids.features.retention.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Repository
public class RetentionJdbcRepository {

    private final JdbcTemplate jdbcTemplate;

    public RetentionJdbcRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Finds completed operation plans whose media expires exactly {@code daysBefore} days from {@code today}.
     * expires_date = updated_at::date + retentionDays; days_remaining = expires_date - today
     */
    public List<Map<String, Object>> findCompletedPlansDueForMediaReminder(
            int retentionDays, LocalDate today, int daysBefore) {
        return jdbcTemplate.queryForList("""
                SELECT op.id AS plan_id,
                       COALESCE(tp.name, 'Chuyến trải nghiệm') AS tour_name,
                       (
                           SELECT count(*)
                           FROM tour_media tm
                           WHERE tm.tour_id = op.id
                             AND tm.status = 'APPROVED'
                             AND tm.incident_id IS NULL
                       ) AS media_count
                FROM operation_plans op
                JOIN bookings b ON b.id = op.booking_id
                LEFT JOIN tour_packages tp ON tp.id = b.tour_package_id
                WHERE op.status = 'COMPLETED'
                  AND (op.updated_at::date + CAST(? AS int)) = (CAST(? AS date) + CAST(? AS int))
                """,
                retentionDays,
                today,
                daysBefore);
    }

    // =========================================================================
    // Face retention purge helpers
    // =========================================================================

    public int deleteEmbeddings(UUID rosterStudentId) {
        return jdbcTemplate.update("DELETE FROM face_embedding WHERE roster_student_id = ?", rosterStudentId);
    }

    public int deleteEnrollmentCaptures(UUID rosterStudentId) {
        if (!tableExists("face_enrollment_capture")) {
            return 0;
        }
        return jdbcTemplate.update("DELETE FROM face_enrollment_capture WHERE roster_student_id = ?", rosterStudentId);
    }

    public int clearRosterProfileImage(UUID rosterStudentId, String setClauses) {
        return jdbcTemplate.update(
                "UPDATE booking_roster_students SET " + setClauses + ", updated_at = now() WHERE id = ?",
                rosterStudentId);
    }

    public List<UUID> findCaptureDocumentIds(UUID rosterStudentId) {
        if (!tableExists("face_enrollment_capture")) {
            return List.of();
        }
        return jdbcTemplate.query(
                "SELECT document_metadata_id FROM face_enrollment_capture WHERE roster_student_id = ?",
                (rs, n) -> rs.getObject("document_metadata_id", UUID.class),
                rosterStudentId);
    }

    public UUID findProfileImageDocumentMetadataId(UUID rosterStudentId) {
        List<UUID> ids = jdbcTemplate.query(
                "SELECT profile_image_document_metadata_id FROM booking_roster_students WHERE id = ?",
                (rs, n) -> rs.getObject("profile_image_document_metadata_id", UUID.class),
                rosterStudentId);
        return ids.isEmpty() ? null : ids.get(0);
    }

    public boolean tableExists(String table) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM information_schema.tables WHERE table_name = ?)",
                Boolean.class, table));
    }

    public boolean columnExists(String table, String column) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_name = ? AND column_name = ?)",
                Boolean.class, table, column));
    }
}
