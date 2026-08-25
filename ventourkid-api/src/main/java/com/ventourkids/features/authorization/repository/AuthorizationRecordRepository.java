package com.ventourkids.features.authorization.repository;

import com.ventourkids.features.authorization.entity.AuthorizationRecord;
import com.ventourkids.features.authorization.entity.AuthorizationScope;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AuthorizationRecordRepository extends JpaRepository<AuthorizationRecord, UUID> {

    /**
     * Active rows for plan+student+scope. Prefer authorized, then latest confirmation.
     * Callers should use {@link #findActive} — this list form tolerates duplicate active
     * rows if the partial unique index was missing or raced historically.
     */
    @Query("""
            SELECT r FROM AuthorizationRecord r
            WHERE r.operationPlanId = :planId
              AND r.rosterStudentId = :studentId
              AND r.scope = :scope
              AND r.supersededAt IS NULL
            ORDER BY CASE WHEN r.authorized = true THEN 0 ELSE 1 END,
                     r.confirmedAt DESC,
                     r.id DESC
            """)
    List<AuthorizationRecord> findActiveList(
            @Param("planId") UUID planId,
            @Param("studentId") UUID studentId,
            @Param("scope") AuthorizationScope scope);

    default Optional<AuthorizationRecord> findActive(
            UUID planId, UUID studentId, AuthorizationScope scope) {
        List<AuthorizationRecord> rows = findActiveList(planId, studentId, scope);
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(rows.get(0));
    }

    @Query("""
            SELECT r FROM AuthorizationRecord r
            WHERE r.operationPlanId = :planId
              AND r.supersededAt IS NULL
            ORDER BY r.rosterStudentId, r.scope
            """)
    List<AuthorizationRecord> findAllActiveByPlan(@Param("planId") UUID planId);

    @Query("""
            SELECT r FROM AuthorizationRecord r
            WHERE r.operationPlanId = :planId
              AND r.rosterStudentId = :studentId
              AND r.supersededAt IS NULL
            ORDER BY r.scope
            """)
    List<AuthorizationRecord> findActiveByPlanAndStudent(
            @Param("planId") UUID planId,
            @Param("studentId") UUID studentId);

    @Query("""
            SELECT COUNT(r) > 0 FROM AuthorizationRecord r
            WHERE r.operationPlanId = :planId
              AND r.rosterStudentId = :studentId
              AND r.scope = :scope
              AND r.authorized = true
              AND r.supersededAt IS NULL
            """)
    boolean isAuthorized(
            @Param("planId") UUID planId,
            @Param("studentId") UUID studentId,
            @Param("scope") AuthorizationScope scope);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE AuthorizationRecord r
            SET r.supersededAt = :now
            WHERE r.operationPlanId = :planId
              AND r.rosterStudentId = :studentId
              AND r.scope = :scope
              AND r.supersededAt IS NULL
            """)
    int supersedeActive(
            @Param("planId") UUID planId,
            @Param("studentId") UUID studentId,
            @Param("scope") AuthorizationScope scope,
            @Param("now") Instant now);

    @Query("""
            SELECT r FROM AuthorizationRecord r
            WHERE r.operationPlanId = :planId
              AND r.rosterStudentId IN :studentIds
              AND r.scope = :scope
              AND r.authorized = true
              AND r.supersededAt IS NULL
            """)
    List<AuthorizationRecord> findAuthorizedStudents(
            @Param("planId") UUID planId,
            @Param("studentIds") Collection<UUID> studentIds,
            @Param("scope") AuthorizationScope scope);
}
