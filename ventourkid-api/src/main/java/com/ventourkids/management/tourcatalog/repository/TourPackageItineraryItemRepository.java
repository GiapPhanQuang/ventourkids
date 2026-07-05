package com.ventourkids.management.tourcatalog.repository;

import com.ventourkids.management.tourcatalog.entity.TourPackageItineraryItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/**
 * Repository for tour package itinerary items.
 */
public interface TourPackageItineraryItemRepository extends JpaRepository<TourPackageItineraryItem, UUID> {

    List<TourPackageItineraryItem> findByTourPackage_IdOrderByStartTimeAsc(UUID tourPackageId);
}
