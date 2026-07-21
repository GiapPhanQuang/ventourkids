package com.ventourkids.management.transportsupplier.repository;

import com.ventourkids.management.transportsupplier.entity.Vehicle;
import com.ventourkids.management.transportsupplier.entity.VehicleStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface VehicleRepository extends JpaRepository<Vehicle, UUID> {

    boolean existsByPlateNumber(String normalizedPlate);

    // keyword đã là pattern "%...%" viết thường sẵn từ service — xem TourGuideProfileRepository.search
    // để biết lý do không dùng CONCAT/`||` với bind param trong JPQL trên Postgres.
    @Query("""
        SELECT v FROM Vehicle v JOIN FETCH v.vehicleType t JOIN FETCH v.provider p
        WHERE (:status IS NULL OR v.status = :status)
          AND (:providerId IS NULL OR p.id = :providerId)
          AND (:typeId IS NULL OR t.id = :typeId)
          AND (:keyword IS NULL OR LOWER(v.plateNumber) LIKE :keyword)
        ORDER BY v.plateNumber ASC
        """)
    List<Vehicle> search(@Param("status") VehicleStatus status, @Param("providerId") UUID providerId,
            @Param("typeId") UUID typeId, @Param("keyword") String keyword);
}
