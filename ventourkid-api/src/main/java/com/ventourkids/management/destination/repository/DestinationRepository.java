package com.ventourkids.management.destination.repository;

import com.ventourkids.management.destination.entity.Destination;
import com.ventourkids.management.destination.entity.DestinationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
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

    @Query(value = "SELECT * FROM destinations WHERE unaccent(lower(destination_name)) LIKE unaccent(:keyword) "
            + "ORDER BY destination_name ASC LIMIT 20", nativeQuery = true)
    List<Destination> findTop20ByNameUnaccent(@Param("keyword") String keyword);

    /**
     * Name dedupe candidate search — normalizes punctuation/hyphens to spaces on the DB column
     * (mirrors {@link com.ventourkids.management.destination.service.DestinationDedupeService#normalizeName}).
     * Requires Postgres {@code unaccent} extension (V115).
     */
    @Query(value = """
            SELECT * FROM destinations
            WHERE trim(regexp_replace(
                regexp_replace(
                    regexp_replace(lower(unaccent(destination_name)), 'đ', 'd', 'g'),
                    '[^a-z0-9]+', ' ', 'g'),
                '\\s+', ' ', 'g')) LIKE :pattern
            ORDER BY destination_name ASC
            LIMIT 100
            """, nativeQuery = true)
    List<Destination> findByNormalizedNameLike(@Param("pattern") String pattern);

    @Query(value = "SELECT * FROM destinations WHERE regexp_replace(coalesce(phone, ''), '[^0-9]', '', 'g') LIKE '%' || :digits || '%' "
            + "ORDER BY destination_name ASC LIMIT 50", nativeQuery = true)
    List<Destination> findTop20ByPhoneDigitsContaining(@Param("digits") String digits);

    @Query(value = "SELECT * FROM destinations WHERE latitude IS NOT NULL AND longitude IS NOT NULL "
            + "AND latitude BETWEEN :minLat AND :maxLat "
            + "AND longitude BETWEEN :minLng AND :maxLng "
            + "LIMIT 40", nativeQuery = true)
    List<Destination> findNear(
            @Param("minLat") double minLat,
            @Param("maxLat") double maxLat,
            @Param("minLng") double minLng,
            @Param("maxLng") double maxLng);

}
