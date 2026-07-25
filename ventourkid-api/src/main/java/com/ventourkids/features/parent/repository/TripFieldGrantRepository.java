package com.ventourkids.features.parent.repository;

import com.ventourkids.features.parent.entity.TripFieldGrant;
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
 * Repository for {@link TripFieldGrant} entities.
 */
@Repository
public interface TripFieldGrantRepository extends JpaRepository<TripFieldGrant, UUID> {

    /**
     * Find the ACTIVE grant for a given accompanying row.
     */
    @Query("""
            SELECT g FROM TripFieldGrant g
            WHERE g.accompanyingId = :accompanyingId
              AND g.status = 'ACTIVE'
            """)
    Optional<TripFieldGrant> findActiveByAccompanyingId(@Param("accompanyingId") UUID accompanyingId);

    /**
     * Find all ACTIVE grants for an account + plan.
     */
    @Query("""
            SELECT g FROM TripFieldGrant g
            WHERE g.accountId = :accountId
              AND g.operationPlanId = :operationPlanId
              AND g.status = 'ACTIVE'
            """)
    List<TripFieldGrant> findActiveByAccountAndPlan(
            @Param("accountId") UUID accountId,
            @Param("operationPlanId") UUID operationPlanId);

    /**
     * Check if an account has a specific capability for a plan (lazy expiry check).
     */
    @Query("""
            SELECT COUNT(g) > 0 FROM TripFieldGrant g
            WHERE g.accountId = :accountId
              AND g.operationPlanId = :operationPlanId
              AND g.status = 'ACTIVE'
              AND g.expiresAt > :now
              AND CAST(g.capabilities AS string) LIKE CONCAT('%', :capability, '%')
            """)
    boolean hasActiveCapability(
            @Param("accountId") UUID accountId,
            @Param("operationPlanId") UUID operationPlanId,
            @Param("capability") String capability,
            @Param("now") Instant now);

    /**
     * Expire all ACTIVE grants for a plan (called on plan COMPLETED/CANCELLED).
     */
    @Modifying
    @Query("""
            UPDATE TripFieldGrant g
            SET g.status = 'EXPIRED',
                g.updatedAt = :now
            WHERE g.operationPlanId = :operationPlanId
              AND g.status = 'ACTIVE'
            """)
    int expireAllForPlan(
            @Param("operationPlanId") UUID operationPlanId,
            @Param("now") Instant now);

    /**
     * Expire ACTIVE grants whose expires_at has passed (scheduled / lazy cleanup).
     */
    @Modifying
    @Query("""
            UPDATE TripFieldGrant g
            SET g.status = 'EXPIRED',
                g.updatedAt = :now
            WHERE g.status = 'ACTIVE'
              AND g.expiresAt < :now
            """)
    int expireAllPastDue(@Param("now") Instant now);
}
