package com.ventourkids.features.roster.repository;

import com.ventourkids.features.roster.entity.AccompanyingParticipantRole;
import com.ventourkids.features.roster.entity.AccompanyingRosterStatus;
import com.ventourkids.features.roster.entity.BookingRosterAccompanying;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Persists accompanying adults attached to an operation plan roster.
 */
public interface BookingRosterAccompanyingRepository extends JpaRepository<BookingRosterAccompanying, UUID> {
    Optional<BookingRosterAccompanying> findFirstByOperationPlan_IdAndAccompanyingIdentityHashAndRosterStatus(
            UUID operationPlanId, String accompanyingIdentityHash, AccompanyingRosterStatus rosterStatus);

    @Query("""
            select adult.id as id,
                   adult.accompanyingIdentityHash as accompanyingIdentityHash
              from BookingRosterAccompanying adult
             where adult.operationPlan.id = :operationPlanId
               and adult.rosterStatus = :rosterStatus
            """)
    List<ExistingAccompanyingKey> findActiveKeysByOperationPlanId(
            UUID operationPlanId, AccompanyingRosterStatus rosterStatus);

    List<BookingRosterAccompanying> findByOperationPlan_IdAndRosterStatus(
            UUID operationPlanId, AccompanyingRosterStatus rosterStatus);

    boolean existsByOperationPlan_IdAndAccountIdAndRosterStatusAndParticipantRoleIn(
            UUID operationPlanId,
            UUID accountId,
            AccompanyingRosterStatus rosterStatus,
            Collection<AccompanyingParticipantRole> roles);

    List<BookingRosterAccompanying> findByOperationPlan_Id(UUID operationPlanId);

    long countByOperationVehicleIdAndRosterStatus(UUID operationVehicleId, AccompanyingRosterStatus rosterStatus);

    List<BookingRosterAccompanying> findByOperationVehicleIdAndParticipantRoleAndRosterStatus(
            UUID operationVehicleId,
            AccompanyingParticipantRole participantRole,
            AccompanyingRosterStatus rosterStatus);

    List<BookingRosterAccompanying> findByOperationPlan_IdAndParticipantRoleAndRosterStatus(
            UUID operationPlanId,
            AccompanyingParticipantRole participantRole,
            AccompanyingRosterStatus rosterStatus);

    long countByOperationPlan_IdAndParticipantRoleAndRosterStatus(
            UUID operationPlanId,
            AccompanyingParticipantRole participantRole,
            AccompanyingRosterStatus rosterStatus);

    /**
     * Soft-deletes active accompanying rows for REPLACE import, keeping Ops-assigned tour guides.
     * School file re-import must not wipe {@code TOUR_GUIDE} rows (gán HDV vào xe).
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update BookingRosterAccompanying adult
               set adult.rosterStatus = :deletedStatus,
                   adult.updatedAt = :deletedAt
             where adult.operationPlan.id = :operationPlanId
               and adult.rosterStatus = :activeStatus
               and adult.participantRole <> :preservedRole
            """)
    int markSchoolRosterRowsDeletedByOperationPlanId(
            UUID operationPlanId,
            AccompanyingRosterStatus activeStatus,
            AccompanyingRosterStatus deletedStatus,
            Instant deletedAt,
            AccompanyingParticipantRole preservedRole);

    List<BookingRosterAccompanying> findByRetentionExpiresAtBeforeAndAnonymizedAtIsNullAndRosterStatus(
            Instant cutoff, AccompanyingRosterStatus rosterStatus);

    interface ExistingAccompanyingKey {
        UUID getId();

        String getAccompanyingIdentityHash();
    }
}
