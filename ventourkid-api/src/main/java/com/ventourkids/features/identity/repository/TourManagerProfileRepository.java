package com.ventourkids.features.identity.repository;

import com.ventourkids.features.identity.entity.TourManagerProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface TourManagerProfileRepository extends JpaRepository<TourManagerProfile, UUID> {
    Optional<TourManagerProfile> findByAccount_Id(UUID accountId);
}
