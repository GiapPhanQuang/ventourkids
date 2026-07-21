package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.GpsDevice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface GpsDeviceRepository extends JpaRepository<GpsDevice, UUID> {
    Optional<GpsDevice> findByDeviceCode(String deviceCode);
    Optional<GpsDevice> findByCredentialRef(String credentialRef);
    boolean existsByDeviceCode(String deviceCode);
}
