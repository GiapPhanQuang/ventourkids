package com.ventourkids.management.operationplan.repository;

import com.ventourkids.management.operationplan.entity.OperationVehicle;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface OperationVehicleRepository extends JpaRepository<OperationVehicle, UUID> {
    boolean existsByOperationPlanId(UUID operationPlanId);

    List<OperationVehicle> findByOperationPlanIdOrderByCreatedAtAsc(UUID operationPlanId);

    List<OperationVehicle> findByVehicleId(UUID vehicleId);

    List<OperationVehicle> findByTrackerDeviceCodeIgnoreCase(String trackerDeviceCode);

    List<OperationVehicle> findByTourGuideProfileId(UUID tourGuideProfileId);

    boolean existsByOperationPlanIdAndVehicleIdAndIdNot(UUID operationPlanId, UUID vehicleId, UUID id);

    boolean existsByOperationPlanIdAndTourGuideProfileIdAndIdNot(
            UUID operationPlanId, UUID tourGuideProfileId, UUID id);

    boolean existsByOperationPlanIdAndTourGuideProfileId(UUID operationPlanId, UUID tourGuideProfileId);

    @Query("""
            select count(ov) > 0
            from OperationVehicle ov
            where ov.operationPlanId = :operationPlanId
              and lower(ov.trackerDeviceCode) = lower(:trackerDeviceCode)
              and ov.id <> :id
            """)
    boolean existsOtherByOperationPlanIdAndTrackerDeviceCodeIgnoreCase(
            @Param("operationPlanId") UUID operationPlanId,
            @Param("trackerDeviceCode") String trackerDeviceCode,
            @Param("id") UUID id);

    @Query("""
            select count(ov) > 0
            from OperationVehicle ov
            where ov.operationPlanId = :operationPlanId
              and lower(ov.trackerDeviceCode) = lower(:trackerDeviceCode)
            """)
    boolean existsByOperationPlanIdAndTrackerDeviceCodeIgnoreCase(
            @Param("operationPlanId") UUID operationPlanId,
            @Param("trackerDeviceCode") String trackerDeviceCode);
}
