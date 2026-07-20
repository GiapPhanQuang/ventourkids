package com.ventourkids.features.roster.repository;

import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.entity.RosterStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Persists the students attached to an operation plan roster.
 */
public interface BookingRosterStudentRepository extends JpaRepository<BookingRosterStudent, UUID> {
    boolean existsByOperationPlan_IdAndRosterIdentityHashAndRosterStatus(
            UUID operationPlanId, String rosterIdentityHash, RosterStatus rosterStatus);

    boolean existsByOperationPlan_IdAndStudentCodeHashAndRosterStatus(
            UUID operationPlanId, String studentCodeHash, RosterStatus rosterStatus);

    Optional<BookingRosterStudent> findFirstByOperationPlan_IdAndRosterIdentityHashAndRosterStatus(
            UUID operationPlanId, String rosterIdentityHash, RosterStatus rosterStatus);

    Optional<BookingRosterStudent> findFirstByOperationPlan_IdAndStudentCodeHashAndRosterStatus(
            UUID operationPlanId, String studentCodeHash, RosterStatus rosterStatus);

    @Query("""
            select student.id as id,
                   student.rosterIdentityHash as rosterIdentityHash,
                   student.studentCodeHash as studentCodeHash
              from BookingRosterStudent student
             where student.operationPlan.id = :operationPlanId
               and student.rosterStatus = :rosterStatus
            """)
    List<ExistingRosterKey> findActiveRosterKeysByOperationPlanId(UUID operationPlanId, RosterStatus rosterStatus);

    List<BookingRosterStudent> findByOperationPlan_Id(UUID operationPlanId);

    List<BookingRosterStudent> findByOperationPlan_IdAndRosterStatus(UUID operationPlanId, RosterStatus rosterStatus);

    /** Gate G11-group (EDS-002 §6) — còn em ACTIVE nào chưa xếp nhóm không. */
    long countByOperationPlan_IdAndRosterStatusAndOperationGroupIsNull(UUID operationPlanId, RosterStatus rosterStatus);

    /** Gate G11-vehicle (BR-32) — sĩ số học sinh của 1 nhóm cụ thể. */
    long countByOperationGroup_IdAndRosterStatus(UUID operationGroupId, RosterStatus rosterStatus);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update BookingRosterStudent student
               set student.rosterStatus = :deletedStatus,
                   student.updatedAt = :deletedAt
             where student.operationPlan.id = :operationPlanId
               and student.rosterStatus = :activeStatus
            """)
    int markRowsDeletedByOperationPlanId(
            UUID operationPlanId,
            RosterStatus activeStatus,
            RosterStatus deletedStatus,
            Instant deletedAt);

    List<BookingRosterStudent> findByRetentionExpiresAtBeforeAndAnonymizedAtIsNullAndRosterStatus(
            Instant cutoff, RosterStatus rosterStatus);

    interface ExistingRosterKey {
        UUID getId();

        String getRosterIdentityHash();

        String getStudentCodeHash();
    }
}
