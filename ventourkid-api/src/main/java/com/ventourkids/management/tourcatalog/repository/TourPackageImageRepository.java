package com.ventourkids.management.tourcatalog.repository;

import com.ventourkids.management.tourcatalog.entity.TourPackageImage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface TourPackageImageRepository extends JpaRepository<TourPackageImage, UUID> {
    List<TourPackageImage> findByTourPackage_IdOrderBySortOrderAscCreatedAtAsc(UUID tourPackageId);

    List<TourPackageImage> findByTourPackage_IdInOrderByTourPackage_IdAscSortOrderAscCreatedAtAsc(
            Collection<UUID> tourPackageIds);

    Optional<TourPackageImage> findByIdAndTourPackage_Id(UUID id, UUID tourPackageId);

    long countByTourPackage_Id(UUID tourPackageId);
}
