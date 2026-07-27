package com.ventourkids.management.tourcatalog.repository;

import com.ventourkids.management.activity.entity.ActivityKind;
import com.ventourkids.management.tourcatalog.entity.TourPackageItineraryItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/**
 * Repository for tour package itinerary items.
 */
public interface TourPackageItineraryItemRepository extends JpaRepository<TourPackageItineraryItem, UUID> {

    List<TourPackageItineraryItem> findByTourPackage_IdOrderByDayNoAscTimeOfDayAsc(UUID tourPackageId);

    List<TourPackageItineraryItem> findByTourPackage_IdOrderBySortOrderAscDayNoAscTimeOfDayAsc(UUID tourPackageId);

    /** Guard: a package may hold at most one PICKUP and one DROPOFF anchor slot. */
    boolean existsByTourPackage_IdAndKind(UUID tourPackageId, ActivityKind kind);
}
