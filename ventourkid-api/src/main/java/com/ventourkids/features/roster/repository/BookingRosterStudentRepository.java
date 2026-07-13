package com.ventourkids.features.roster.repository;

import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.entity.RosterStatus;
import org.springframework.data.jpa.repository.JpaRepository;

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

    List<BookingRosterStudent> findByOperationPlan_Id(UUID operationPlanId);

    List<BookingRosterStudent> findByOperationPlan_IdAndRosterStatus(UUID operationPlanId, RosterStatus rosterStatus);

    List<BookingRosterStudent> findByRetentionExpiresAtBeforeAndAnonymizedAtIsNullAndRosterStatus(
            Instant cutoff, RosterStatus rosterStatus);
}
