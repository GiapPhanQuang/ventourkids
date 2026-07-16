package com.ventourkids.features.identity.repository;

import com.ventourkids.features.identity.entity.SalesStaffProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface SalesStaffProfileRepository extends JpaRepository<SalesStaffProfile, UUID> {
    Optional<SalesStaffProfile> findByAccount_Id(UUID accountId);

    /** Deterministic ordering for round-robin booking assignment (see BookingServiceImpl). */
    List<SalesStaffProfile> findAllByOrderByCreatedAtAscIdAsc();
}
