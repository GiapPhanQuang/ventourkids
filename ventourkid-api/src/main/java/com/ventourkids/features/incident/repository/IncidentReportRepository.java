package com.ventourkids.features.incident.repository;

import com.ventourkids.features.incident.entity.IncidentReport;
import com.ventourkids.features.incident.entity.IncidentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * JPA repository for {@link IncidentReport} (Epic 17 — UC-INC-01 to UC-INC-06).
 */
public interface IncidentReportRepository extends JpaRepository<IncidentReport, UUID> {

    /** All incidents for a specific tour, newest first. */
    List<IncidentReport> findByTourIdOrderByCreatedAtDesc(UUID tourId);

    /** All incidents for a tour filtered by status. */
    List<IncidentReport> findByTourIdAndStatusOrderByCreatedAtDesc(UUID tourId, IncidentStatus status);

    /** Field tours scoped by operation plan (mobile tourId). */
    List<IncidentReport> findByTourInstanceIdOrderByCreatedAtDesc(UUID tourInstanceId);

    List<IncidentReport> findByTourInstanceIdAndStatusOrderByCreatedAtDesc(
            UUID tourInstanceId, IncidentStatus status);

    /** All incidents across tours, newest first (management dashboard). */
    List<IncidentReport> findAllByOrderByCreatedAtDesc();

    /** All incidents filtered by status across tours. */
    List<IncidentReport> findByStatusOrderByCreatedAtDesc(IncidentStatus status);

    /** All incidents reported by a specific user (Guide/Teacher view). */
    List<IncidentReport> findByReporterIdOrderByCreatedAtDesc(UUID reporterId);

    /**
     * Incidents that are still OPEN and have exceeded the auto-escalation window.
     * Used by the {@code IncidentReviewService} scheduled task (BR-102).
     *
     * @param cutoff incidents created before this time that are still OPEN
     */
    @Query("SELECT r FROM IncidentReport r WHERE r.status = 'OPEN' AND r.createdAt < :cutoff")
    List<IncidentReport> findOpenIncidentsOlderThan(@Param("cutoff") Instant cutoff);

    /**
     * Incidents involving a specific student (parent view — UC-PAR-09).
     * Uses LIKE on the JSON affectedStudentIds column for cross-context lookup.
     */
    @Query("SELECT r FROM IncidentReport r WHERE r.affectedStudentIds LIKE CONCAT('%', :studentId, '%')")
    List<IncidentReport> findByAffectedStudentId(@Param("studentId") String studentId);

    @Query(value = """
            SELECT ir.*
            FROM incident_reports ir
            JOIN bookings b ON b.id = ir.tour_id
            LEFT JOIN user_profiles srp
              ON srp.id = b.school_representative_profile_id
             AND srp.role_type = 'SCHOOL_REP'
            WHERE COALESCE(b.school_id, srp.school_id) = :schoolId
            ORDER BY ir.created_at DESC
            """, nativeQuery = true)
    List<IncidentReport> findBySchoolIdOrderByCreatedAtDesc(@Param("schoolId") UUID schoolId);

    @Query(value = """
            SELECT ir.*
            FROM incident_reports ir
            JOIN bookings b ON b.id = ir.tour_id
            LEFT JOIN user_profiles srp
              ON srp.id = b.school_representative_profile_id
             AND srp.role_type = 'SCHOOL_REP'
            WHERE COALESCE(b.school_id, srp.school_id) = :schoolId
              AND ir.status = :status
            ORDER BY ir.created_at DESC
            """, nativeQuery = true)
    List<IncidentReport> findBySchoolIdAndStatusOrderByCreatedAtDesc(
            @Param("schoolId") UUID schoolId,
            @Param("status") String status);
}
