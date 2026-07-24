package com.ventourkids.features.parent.repository;

import com.ventourkids.features.parent.entity.ParentInvitation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository for {@link ParentInvitation} entities.
 */
@Repository
public interface ParentInvitationRepository extends JpaRepository<ParentInvitation, UUID> {

    /**
     * Find a PENDING invitation by its SHA-256 token hash.
     */
    Optional<ParentInvitation> findByTokenHash(String tokenHash);

    /**
     * Find the PENDING invitation for a given account + plan + kind (at most one due to unique index).
     */
    @Query("""
            SELECT i FROM ParentInvitation i
            WHERE i.accountId = :accountId
              AND i.operationPlanId = :operationPlanId
              AND i.inviteKind = :inviteKind
              AND i.status = 'PENDING'
            """)
    Optional<ParentInvitation> findPending(
            @Param("accountId") UUID accountId,
            @Param("operationPlanId") UUID operationPlanId,
            @Param("inviteKind") String inviteKind);

    /**
     * List all invitations (any status) for a given account + plan.
     */
    @Query("""
            SELECT i FROM ParentInvitation i
            WHERE i.accountId = :accountId
              AND i.operationPlanId = :operationPlanId
            ORDER BY i.createdAt DESC
            """)
    List<ParentInvitation> findAllForAccountAndPlan(
            @Param("accountId") UUID accountId,
            @Param("operationPlanId") UUID operationPlanId);

    /**
     * Bulk-revoke PENDING invitations for an account+plan+kind (used before issuing a new token).
     */
    @Modifying
    @Query("""
            UPDATE ParentInvitation i
            SET i.status = 'REVOKED',
                i.revokedAt = :now,
                i.updatedAt = :now
            WHERE i.accountId = :accountId
              AND i.operationPlanId = :operationPlanId
              AND i.inviteKind = :inviteKind
              AND i.status = 'PENDING'
            """)
    int revokeAllPending(
            @Param("accountId") UUID accountId,
            @Param("operationPlanId") UUID operationPlanId,
            @Param("inviteKind") String inviteKind,
            @Param("now") Instant now);

    /**
     * List all PENDING invitations for a given operation plan (for list endpoint).
     */
    @Query("""
            SELECT i FROM ParentInvitation i
            WHERE i.operationPlanId = :operationPlanId
            ORDER BY i.lastSentAt DESC
            """)
    List<ParentInvitation> findAllByOperationPlanId(@Param("operationPlanId") UUID operationPlanId);

    /**
     * Expire PENDING invitations whose expires_at has passed.
     */
    @Modifying
    @Query("""
            UPDATE ParentInvitation i
            SET i.status = 'EXPIRED',
                i.updatedAt = :now
            WHERE i.status = 'PENDING'
              AND i.expiresAt < :now
            """)
    int expireAllPendingPastDue(@Param("now") Instant now);
}
