package com.ventourkids.features.identity.repository;

import com.ventourkids.features.identity.entity.TourOperatorStaffProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface TourOperatorStaffProfileRepository extends JpaRepository<TourOperatorStaffProfile, UUID> {
    Optional<TourOperatorStaffProfile> findByAccount_Id(UUID accountId);
}
