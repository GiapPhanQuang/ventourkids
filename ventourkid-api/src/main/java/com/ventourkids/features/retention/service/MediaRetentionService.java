package com.ventourkids.features.retention.service;

import com.ventourkids.features.incident.entity.IncidentEvidenceItem;
import com.ventourkids.features.incident.entity.IncidentReport;
import com.ventourkids.features.incident.repository.IncidentReportRepository;
import com.ventourkids.features.media.service.TourMediaService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Hard-deletes APPROVED tour media after MEDIA retention window, excluding incident-linked content.
 */
@Service
public class MediaRetentionService {

    private static final Logger log = LoggerFactory.getLogger(MediaRetentionService.class);

    private final RetentionLegalHoldService legalHoldService;
    private final TourMediaService tourMediaService;
    private final IncidentReportRepository incidentReportRepository;

    public MediaRetentionService(
            RetentionLegalHoldService legalHoldService,
            TourMediaService tourMediaService,
            IncidentReportRepository incidentReportRepository) {
        this.legalHoldService = legalHoldService;
        this.tourMediaService = tourMediaService;
        this.incidentReportRepository = incidentReportRepository;
    }

    @Transactional
    public int purgeByOperationPlan(UUID planId) {
        if (legalHoldService.hasOpenIncident(planId)) {
            log.info("Skipping media purge for plan {} due to OPEN incident legal hold", planId);
            return 0;
        }

        Set<UUID> excludedDocs = collectIncidentEvidenceDocumentIds(planId);
        int deleted = tourMediaService.hardDeleteExpiredForTour(
                planId,
                excludedDocs,
                "MEDIA retention HARD_DELETE after tour COMPLETED");

        if (deleted > 0) {
            log.info("Media retention purged {} items for plan {}", deleted, planId);
        }
        return deleted;
    }

    private Set<UUID> collectIncidentEvidenceDocumentIds(UUID planId) {
        Set<UUID> ids = new HashSet<>();
        List<IncidentReport> reports = new ArrayList<>();
        reports.addAll(incidentReportRepository.findByTourIdOrderByCreatedAtDesc(planId));
        reports.addAll(incidentReportRepository.findByTourInstanceIdOrderByCreatedAtDesc(planId));
        for (IncidentReport report : reports) {
            if (report.getEvidences() == null) {
                continue;
            }
            for (IncidentEvidenceItem evidence : report.getEvidences()) {
                if (evidence.getDocumentMetadataId() != null) {
                    ids.add(evidence.getDocumentMetadataId());
                }
            }
        }
        return ids;
    }
}
