package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.IncidentReport;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface TrackingIncidentReportRepository extends org.springframework.data.jpa.repository.JpaRepository<IncidentReport, UUID> {
    Optional<IncidentReport> findByIdempotencyKey(String idempotencyKey);
}
