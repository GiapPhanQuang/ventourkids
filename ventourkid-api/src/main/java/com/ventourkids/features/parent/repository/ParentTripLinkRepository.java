package com.ventourkids.features.parent.repository;

import com.ventourkids.features.parent.entity.ParentTripLink;
import com.ventourkids.features.parent.entity.ParentTripLinkStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ParentTripLinkRepository extends JpaRepository<ParentTripLink, UUID> {
    Optional<ParentTripLink> findFirstByParentProfileIdAndOperationPlanIdAndRosterStudentIdOrderByUpdatedAtDesc(
            UUID parentProfileId,
            UUID operationPlanId,
            UUID rosterStudentId);

    List<ParentTripLink> findByParentProfileIdAndStatusAndExpiresAtAfter(
            UUID parentProfileId,
            ParentTripLinkStatus status,
            Instant now);

    /**
     * ACTIVE, non-expired link for a specific student, optionally scoped to one operation plan,
     * matched by account id (parentUserId) OR resolved parent-profile id — mirrors
     * IncidentAccessPolicyService.assertParentLinkedToStudent's former raw SQL.
     * {@code operationPlanId}/{@code parentProfileId} may be null (same "hint"/"no profile yet"
     * semantics as the original query).
     */
    @Query("""
            SELECT COUNT(t) > 0 FROM ParentTripLink t
            WHERE t.rosterStudentId = :rosterStudentId
              AND t.status = com.ventourkids.features.parent.entity.ParentTripLinkStatus.ACTIVE
              AND (t.expiresAt IS NULL OR t.expiresAt > CURRENT_TIMESTAMP)
              AND (:operationPlanId IS NULL OR t.operationPlanId = :operationPlanId)
              AND (t.parentUserId = :parentUserId OR t.parentProfileId = :parentProfileId)
            """)
    boolean existsActiveForStudent(
            @Param("rosterStudentId") UUID rosterStudentId,
            @Param("operationPlanId") UUID operationPlanId,
            @Param("parentUserId") UUID parentUserId,
            @Param("parentProfileId") UUID parentProfileId);

    /**
     * ACTIVE, non-expired link for an operation plan (any student), matched by account id OR
     * resolved parent-profile id — plan-scoped, no student filter. Used by the booking-id fallback
     * branch of IncidentAccessPolicyService.isTourParticipant.
     */
    @Query("""
            SELECT COUNT(t) > 0 FROM ParentTripLink t
            WHERE t.operationPlanId = :operationPlanId
              AND t.status = com.ventourkids.features.parent.entity.ParentTripLinkStatus.ACTIVE
              AND (t.expiresAt IS NULL OR t.expiresAt > CURRENT_TIMESTAMP)
              AND (t.parentUserId = :parentUserId OR t.parentProfileId = :parentProfileId)
            """)
    boolean existsActiveForOperationPlan(
            @Param("operationPlanId") UUID operationPlanId,
            @Param("parentUserId") UUID parentUserId,
            @Param("parentProfileId") UUID parentProfileId);

    /**
     * Same as {@link #existsActiveForOperationPlan} but restricted to a jsonb array of roster
     * student ids ({@code affectedStudentIdsJson}, e.g. {@code ["uuid1","uuid2"]}) — matches
     * IncidentAccessPolicyService.parentLinkedToAnyAffectedStudent's former raw SQL. Native query:
     * {@code jsonb_array_elements_text} has no JPQL equivalent.
     */
    @Query(value = """
            SELECT EXISTS (
                SELECT 1
                FROM parent_links pl
                WHERE pl.status = 'ACTIVE'
                  AND (pl.expires_at IS NULL OR pl.expires_at > now())
                  AND (
                        pl.parent_user_id = :parentUserId
                     OR pl.parent_profile_id = :parentProfileId
                  )
                  AND (
                        (CAST(:operationPlanId AS uuid) IS NOT NULL AND pl.operation_plan_id = CAST(:operationPlanId AS uuid))
                     OR (
                            CAST(:bookingId AS uuid) IS NOT NULL
                        AND pl.operation_plan_id IN (
                                SELECT op.id FROM operation_plans op WHERE op.booking_id = CAST(:bookingId AS uuid)
                            )
                        )
                  )
                  AND pl.roster_student_id::text IN (
                        SELECT jsonb_array_elements_text(CAST(:affectedStudentIdsJson AS jsonb))
                  )
            )
            """, nativeQuery = true)
    boolean existsActiveForAnyAffectedStudent(
            @Param("parentUserId") UUID parentUserId,
            @Param("parentProfileId") UUID parentProfileId,
            @Param("operationPlanId") UUID operationPlanId,
            @Param("bookingId") UUID bookingId,
            @Param("affectedStudentIdsJson") String affectedStudentIdsJson);
}
