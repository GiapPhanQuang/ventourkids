package com.ventourkids.features.retention.service;

import com.ventourkids.features.incident.entity.IncidentStatus;
import com.ventourkids.features.incident.repository.IncidentReportRepository;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Legal hold when an operation plan still has an OPEN incident (post-tour retention skip).
 */
@Component
public class RetentionLegalHoldService {

    private final IncidentReportRepository incidentReportRepository;

    public RetentionLegalHoldService(IncidentReportRepository incidentReportRepository) {
        this.incidentReportRepository = incidentReportRepository;
    }

    public boolean hasOpenIncident(UUID operationPlanId) {
        if (operationPlanId == null) {
            return false;
        }
        boolean byTour = !incidentReportRepository
                .findByTourIdAndStatusOrderByCreatedAtDesc(operationPlanId, IncidentStatus.OPEN)
                .isEmpty();
        if (byTour) {
            return true;
        }
        return !incidentReportRepository
                .findByTourInstanceIdAndStatusOrderByCreatedAtDesc(operationPlanId, IncidentStatus.OPEN)
                .isEmpty();
    }
}
