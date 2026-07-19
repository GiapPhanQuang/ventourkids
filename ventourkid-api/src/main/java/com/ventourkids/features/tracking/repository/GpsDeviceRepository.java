package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.GpsDevice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.util.Optional;
import java.util.UUID;

public interface GpsDeviceRepository extends JpaRepository<GpsDevice, UUID>, JpaSpecificationExecutor<GpsDevice> {
    Optional<GpsDevice> findByDeviceCode(String deviceCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select device from GpsDevice device where device.deviceCode = :deviceCode")
    Optional<GpsDevice> findLockedByDeviceCode(@Param("deviceCode") String deviceCode);
    
    java.util.List<GpsDevice> findByTrackerStateInAndLastSeenAtBefore(
            java.util.Collection<com.ventourkids.features.tracking.entity.TrackerState> states, 
            java.time.Instant cutoff);

    java.util.List<GpsDevice> findByTrackerStateIn(
            java.util.Collection<com.ventourkids.features.tracking.entity.TrackerState> states);
}
