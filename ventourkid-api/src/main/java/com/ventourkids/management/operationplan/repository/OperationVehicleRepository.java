package com.ventourkids.management.operationplan.repository;

import com.ventourkids.management.operationplan.entity.OperationVehicle;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OperationVehicleRepository extends JpaRepository<OperationVehicle, UUID> {
    boolean existsByOperationPlanId(UUID operationPlanId);

    List<OperationVehicle> findByOperationPlanIdOrderByCreatedAtAsc(UUID operationPlanId);

    List<OperationVehicle> findByTourGuideProfileId(UUID tourGuideProfileId);

    Optional<OperationVehicle> findByOperationPlanIdAndTourGuideProfileId(
            UUID operationPlanId, UUID tourGuideProfileId);

    boolean existsByOperationPlanIdAndTourGuideProfileIdAndIdNot(
            UUID operationPlanId, UUID tourGuideProfileId, UUID id);

    boolean existsByOperationPlanIdAndTourGuideProfileId(UUID operationPlanId, UUID tourGuideProfileId);

    @Query(value = """
            SELECT *
            FROM operation_vehicles
            WHERE plate_number IS NOT NULL
              AND btrim(plate_number) <> ''
              AND regexp_replace(upper(btrim(plate_number)), '[\\s.\\-]', '', 'g') = :normalized
            """, nativeQuery = true)
    List<OperationVehicle> findByNormalizedPlateNumber(@Param("normalized") String normalized);
}
