package com.ventourkids.management.gpsdevice.repository;

import com.ventourkids.management.gpsdevice.entity.Tracker;
import com.ventourkids.management.gpsdevice.entity.TrackerStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface TrackerRepository extends JpaRepository<Tracker, UUID> {

    boolean existsByDeviceCode(String normalizedCode);

    Optional<Tracker> findByDeviceCode(String normalizedCode);

    // keyword đã là pattern "%...%" viết thường sẵn từ service — xem TourGuideProfileRepository.search
    // để biết lý do không dùng CONCAT/`||` với bind param trong JPQL trên Postgres.
    @Query("""
        SELECT t FROM Tracker t
        WHERE (:status IS NULL OR t.status = :status)
          AND (:keyword IS NULL OR LOWER(t.deviceCode) LIKE :keyword)
        ORDER BY t.deviceCode ASC
        """)
    List<Tracker> search(@Param("status") TrackerStatus status, @Param("keyword") String keyword);
}
