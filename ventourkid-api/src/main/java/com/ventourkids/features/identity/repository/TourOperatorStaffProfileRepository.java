package com.ventourkids.features.identity.repository;

import com.ventourkids.features.identity.entity.AccountStatus;
import com.ventourkids.features.identity.entity.TourOperatorStaffProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface TourOperatorStaffProfileRepository extends JpaRepository<TourOperatorStaffProfile, UUID> {
    Optional<TourOperatorStaffProfile> findByAccount_Id(UUID accountId);

    @Query("""
            select o from TourOperatorStaffProfile o
            join fetch o.account a
            where a.status = :status
            order by a.fullName asc, o.id asc
            """)
    List<TourOperatorStaffProfile> findAllByAccountStatusOrderByName(@Param("status") AccountStatus status);
}
