package com.ventourkids.management.transportsupplier.repository;

import com.ventourkids.management.transportsupplier.entity.VehicleType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface VehicleTypeRepository extends JpaRepository<VehicleType, UUID> {

    boolean existsByNameIgnoreCase(String name);

    // keyword đã là pattern "%...%" viết thường sẵn từ service — xem TourGuideProfileRepository.search
    // để biết lý do không dùng CONCAT/`||` với bind param trong JPQL trên Postgres.
    @Query("""
        SELECT t FROM VehicleType t
        WHERE (:keyword IS NULL OR LOWER(t.name) LIKE :keyword)
        ORDER BY t.name ASC
        """)
    List<VehicleType> search(@Param("keyword") String keyword);
}
