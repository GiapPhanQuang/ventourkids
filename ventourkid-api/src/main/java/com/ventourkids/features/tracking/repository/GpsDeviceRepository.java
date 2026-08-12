package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.GpsDevice;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface GpsDeviceRepository extends JpaRepository<GpsDevice, UUID> {
    Optional<GpsDevice> findByDeviceCode(String deviceCode);

    Optional<GpsDevice> findByDeviceCodeIgnoreCase(String deviceCode);
    Optional<GpsDevice> findByCredentialRef(String credentialRef);
    boolean existsByDeviceCode(String deviceCode);

    @Query("""
            SELECT d FROM GpsDevice d
            WHERE (:keyword IS NULL
                   OR LOWER(d.deviceCode) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))
                   OR LOWER(d.credentialRef) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')))
              AND (:credentialStatus IS NULL OR d.credentialStatus = CAST(:credentialStatus AS string))
              AND (:deviceStatus IS NULL OR d.deviceStatus = CAST(:deviceStatus AS string))
            """)
    Page<GpsDevice> search(@Param("keyword") String keyword,
            @Param("credentialStatus") String credentialStatus,
            @Param("deviceStatus") String deviceStatus,
            Pageable pageable);
}
