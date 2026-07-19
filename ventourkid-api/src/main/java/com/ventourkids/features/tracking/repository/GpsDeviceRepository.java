package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.GpsDevice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;
import java.util.UUID;

public interface GpsDeviceRepository extends JpaRepository<GpsDevice, UUID>, JpaSpecificationExecutor<GpsDevice> {
    Optional<GpsDevice> findByDeviceCode(String deviceCode);
    
    java.util.List<GpsDevice> findByTrackerStateInAndLastSeenAtBefore(
            java.util.Collection<com.ventourkids.features.tracking.entity.TrackerState> states, 
            java.time.Instant cutoff);
}
