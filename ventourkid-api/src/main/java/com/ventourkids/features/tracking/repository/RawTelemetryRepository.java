package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.RawTelemetry;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RawTelemetryRepository extends JpaRepository<RawTelemetry, String> {
}
