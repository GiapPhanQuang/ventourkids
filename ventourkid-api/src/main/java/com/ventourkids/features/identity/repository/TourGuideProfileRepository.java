package com.ventourkids.features.identity.repository;

import com.ventourkids.features.identity.entity.TourGuideProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface TourGuideProfileRepository extends JpaRepository<TourGuideProfile, UUID> {
    Optional<TourGuideProfile> findByAccount_Id(UUID accountId);
}
