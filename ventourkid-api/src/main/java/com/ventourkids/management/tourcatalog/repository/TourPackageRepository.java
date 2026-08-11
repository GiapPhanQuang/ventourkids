package com.ventourkids.management.tourcatalog.repository;

import com.ventourkids.management.tourcatalog.entity.TourPackage;
import com.ventourkids.management.tourcatalog.entity.TourPackageStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository for tour packages.
 *
 * <p>The PUBLISHED-only invariant for public access lives HERE, not in
 * controllers/services (KTBMS-TOURPACKAGE-EDS-000 §17.2 C3): public code paths
 * may only call the {@code ...ByStatus...(PUBLISHED)} / {@code findByIdAndStatus}
 * methods. Convenience filters (grade, price range, tag…) are applied in the
 * service on the already-PUBLISHED-only result — they are not security
 * relevant.</p>
 */
public interface TourPackageRepository extends JpaRepository<TourPackage, UUID> {

    List<TourPackage> findByStatusOrderByNameAsc(TourPackageStatus status);

    List<TourPackage> findByNameContainingIgnoreCaseOrderByNameAsc(String keyword);

    List<TourPackage> findByStatusAndNameContainingIgnoreCaseOrderByNameAsc(TourPackageStatus status, String keyword);

    List<TourPackage> findAllByOrderByNameAsc();

    List<TourPackage> findByIdInAndStatus(Collection<UUID> ids, TourPackageStatus status);

    /** Public detail lookup — non-PUBLISHED rows are invisible by query shape. */
    Optional<TourPackage> findByIdAndStatus(UUID id, TourPackageStatus status);

    long countByStatus(TourPackageStatus status);
}
