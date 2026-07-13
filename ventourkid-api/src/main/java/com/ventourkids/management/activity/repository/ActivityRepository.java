package com.ventourkids.management.activity.repository;

import com.ventourkids.management.activity.entity.Activity;
import com.ventourkids.management.activity.entity.ActivityKind;
import com.ventourkids.management.activity.entity.ActivityStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository for catalog activities. Simple derived queries selected by the
 * service depending on present filters — same rationale as
 * DestinationRepository (nullable-param JPQL breaks Postgres type inference).
 */
public interface ActivityRepository extends JpaRepository<Activity, UUID> {

    List<Activity> findByDestination_IdOrderByNameAsc(UUID destinationId);

    List<Activity> findByStatusOrderByNameAsc(ActivityStatus status);

    List<Activity> findByNameContainingIgnoreCaseOrderByNameAsc(String keyword);

    List<Activity> findByStatusAndNameContainingIgnoreCaseOrderByNameAsc(ActivityStatus status, String keyword);

    List<Activity> findByDestination_IdAndStatusOrderByNameAsc(UUID destinationId, ActivityStatus status);

    List<Activity> findByDestination_IdAndNameContainingIgnoreCaseOrderByNameAsc(UUID destinationId, String keyword);

    List<Activity> findByDestination_IdAndStatusAndNameContainingIgnoreCaseOrderByNameAsc(
            UUID destinationId, ActivityStatus status, String keyword);

    List<Activity> findAllByOrderByNameAsc();

    /** Activity hệ thống đón/trả gắn với destination-neo. */
    Optional<Activity> findFirstByDestination_IdAndKind(UUID destinationId, ActivityKind kind);
}
