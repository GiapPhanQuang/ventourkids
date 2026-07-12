package com.ventourkids.features.identity.repository;

import com.ventourkids.features.identity.entity.SchoolRepresentativeProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface SchoolRepresentativeProfileRepository extends JpaRepository<SchoolRepresentativeProfile, UUID> {
    Optional<SchoolRepresentativeProfile> findByAccountId(UUID accountId);

    Optional<SchoolRepresentativeProfile> findByAccount_Id(UUID accountId);
}
