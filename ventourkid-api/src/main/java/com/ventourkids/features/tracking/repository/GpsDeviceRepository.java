package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.GpsDevice;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface GpsDeviceRepository extends JpaRepository<GpsDevice, UUID> {
    Optional<GpsDevice> findByDeviceCode(String deviceCode);
}
