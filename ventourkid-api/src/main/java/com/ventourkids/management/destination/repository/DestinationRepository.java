package com.ventourkids.management.destination.repository;

import com.ventourkids.management.destination.entity.Destination;
import com.ventourkids.management.destination.entity.DestinationStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository for destination partners.
 *
 * <p>Intentionally uses simple derived queries instead of one nullable-parameter
 * JPQL: Postgres cannot infer parameter types for {@code :param IS NULL OR ...}
 * patterns reliably. The service picks the right query based on which filters
 * are present (KTBMS-DESTINATION-EDS-001 §8.3, implementation note).</p>
 */
public interface DestinationRepository extends JpaRepository<Destination, UUID> {

    List<Destination> findByStatusOrderByNameAsc(DestinationStatus status);

    List<Destination> findByNameContainingIgnoreCaseOrderByNameAsc(String keyword);

    List<Destination> findByStatusAndNameContainingIgnoreCaseOrderByNameAsc(DestinationStatus status, String keyword);

    List<Destination> findAllByOrderByNameAsc();

    /** Destination-neo của một trường (đón/trả + toạ độ). Một trường có tối đa một. */
    Optional<Destination> findFirstBySchoolId(UUID schoolId);
}
