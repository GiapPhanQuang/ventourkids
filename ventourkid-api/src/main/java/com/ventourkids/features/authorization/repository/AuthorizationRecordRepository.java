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

    @Query("""
            SELECT r FROM AuthorizationRecord r
            WHERE r.operationPlanId = :planId
              AND r.rosterStudentId = :studentId
              AND r.scope = :scope
              AND r.supersededAt IS NULL
            """)
    Optional<AuthorizationRecord> findActive(
            @Param("planId") UUID planId,
            @Param("studentId") UUID studentId,
            @Param("scope") AuthorizationScope scope);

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
