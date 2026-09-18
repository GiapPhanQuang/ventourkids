package com.ventourkids.management.tourcatalog.repository;

import com.ventourkids.management.activity.entity.ActivityKind;
import com.ventourkids.management.tourcatalog.entity.TourPackageItineraryItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Repository for tour package itinerary items.
 */
public interface TourPackageItineraryItemRepository extends JpaRepository<TourPackageItineraryItem, UUID> {

    List<TourPackageItineraryItem> findByTourPackage_IdOrderByDayNoAscTimeOfDayAsc(UUID tourPackageId);

    @Query("""
            select item
            from TourPackageItineraryItem item
            left join fetch item.activity activity
            left join fetch activity.destination
            where item.tourPackage.id = :tourPackageId
            order by item.sortOrder asc, item.dayNo asc, item.timeOfDay asc
            """)
    List<TourPackageItineraryItem> findByTourPackage_IdOrderBySortOrderAscDayNoAscTimeOfDayAsc(
            @Param("tourPackageId") UUID tourPackageId);

    @Query("""
            select item
            from TourPackageItineraryItem item
            left join fetch item.activity activity
            left join fetch activity.destination
            where item.tourPackage.id in :tourPackageIds
            order by item.tourPackage.id asc, item.sortOrder asc, item.dayNo asc, item.timeOfDay asc
            """)
    List<TourPackageItineraryItem> findByTourPackage_IdInOrderByTourPackage_IdAscSortOrderAscDayNoAscTimeOfDayAsc(
            @Param("tourPackageIds") Collection<UUID> tourPackageIds);

    /** Guard: a package may hold at most one PICKUP and one DROPOFF anchor slot. */
    boolean existsByTourPackage_IdAndKind(UUID tourPackageId, ActivityKind kind);
}
