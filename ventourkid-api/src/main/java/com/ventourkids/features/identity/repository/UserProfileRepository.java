package com.ventourkids.features.identity.repository;

import com.ventourkids.features.identity.entity.UserProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserProfileRepository extends JpaRepository<UserProfile, UUID> {
    Optional<UserProfile> findByAccount_IdAndRoleType(UUID accountId, String roleType);

    List<UserProfile> findByAccount_Id(UUID accountId);

    List<UserProfile> findBySchool_IdAndRoleType(UUID schoolId, String roleType);

    Optional<UserProfile> findByIdAndRoleType(UUID id, String roleType);
}
