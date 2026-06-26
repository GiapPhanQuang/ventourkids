package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.DeviceReplacementLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface DeviceReplacementLogRepository extends JpaRepository<DeviceReplacementLog, UUID> {
}
