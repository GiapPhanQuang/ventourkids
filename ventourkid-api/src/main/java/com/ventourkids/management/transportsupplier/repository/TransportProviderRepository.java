package com.ventourkids.management.transportsupplier.repository;

import com.ventourkids.management.transportsupplier.entity.TransportProvider;
import com.ventourkids.management.transportsupplier.entity.TransportProviderStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface TransportProviderRepository extends JpaRepository<TransportProvider, UUID> {

    // keyword đã là pattern "%...%" viết thường sẵn từ service — xem TourGuideProfileRepository.search
    // để biết lý do không dùng CONCAT/`||` với bind param trong JPQL trên Postgres.
    @Query("""
        SELECT p FROM TransportProvider p
        WHERE (:status IS NULL OR p.status = :status)
          AND (:keyword IS NULL OR LOWER(p.name) LIKE :keyword)
        ORDER BY p.name ASC
        """)
    List<TransportProvider> search(@Param("status") TransportProviderStatus status, @Param("keyword") String keyword);
}
