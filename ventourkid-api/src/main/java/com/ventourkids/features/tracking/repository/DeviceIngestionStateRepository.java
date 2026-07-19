package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.DeviceIngestionState;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface DeviceIngestionStateRepository extends JpaRepository<DeviceIngestionState, UUID> {
    Optional<DeviceIngestionState> findByDeviceIdAndBootId(UUID deviceId, UUID bootId);
}

