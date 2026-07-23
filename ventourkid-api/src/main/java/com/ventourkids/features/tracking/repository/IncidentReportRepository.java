package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.IncidentReport;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface IncidentReportRepository extends JpaRepository<IncidentReport, UUID> {
    List<IncidentReport> findByOperationPlanId(UUID operationPlanId);
    Optional<IncidentReport> findByIdempotencyKey(String idempotencyKey);
}
