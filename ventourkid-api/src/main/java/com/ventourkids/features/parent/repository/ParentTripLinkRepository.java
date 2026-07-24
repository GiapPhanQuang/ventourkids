package com.ventourkids.features.parent.repository;

import com.ventourkids.features.parent.entity.ParentTripLink;
import com.ventourkids.features.parent.entity.ParentTripLinkStatus;
import org.springframework.data.jpa.repository.JpaRepository;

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
}
