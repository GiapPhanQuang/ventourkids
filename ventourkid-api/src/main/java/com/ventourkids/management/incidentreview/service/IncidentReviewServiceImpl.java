package com.ventourkids.management.incidentreview.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.incident.dto.IncidentEvidenceResponse;
import com.ventourkids.features.incident.dto.IncidentReportResponse;
import com.ventourkids.features.incident.dto.IncidentSummaryResponse;
import com.ventourkids.features.incident.entity.IncidentEvidence;
import com.ventourkids.features.incident.entity.IncidentReport;
import com.ventourkids.features.incident.entity.IncidentSeverity;
import com.ventourkids.features.incident.entity.IncidentStatus;
import com.ventourkids.features.incident.event.IncidentEscalatedEvent;
import com.ventourkids.features.incident.event.IncidentResolvedEvent;
import com.ventourkids.features.incident.repository.IncidentEvidenceRepository;
import com.ventourkids.features.incident.repository.IncidentReportRepository;
import com.ventourkids.management.incidentreview.dto.EscalateIncidentRequest;
import com.ventourkids.management.incidentreview.dto.IncidentStatisticsResponse;
import com.ventourkids.management.incidentreview.dto.ResolveIncidentRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Tour Manager review operations and scheduled auto-escalation (BR-102).
 *
 * <p>Auto-escalation window defaults to 30 minutes but is configurable via
 * {@code incident.auto-escalate-minutes} application property (BR-102 defers
 * the exact value to configuration).</p>
 */
@Service
public class IncidentReviewServiceImpl implements IncidentReviewService {

    private static final Logger log = LoggerFactory.getLogger(IncidentReviewServiceImpl.class);

    /**
     * Minutes before an unacknowledged OPEN incident is automatically escalated (BR-102).
     * Default: 30 — override with {@code incident.auto-escalate-minutes} in application.yml.
     */
    @Value("${incident.auto-escalate-minutes:30}")
    private int autoEscalateMinutes;

    private static final UUID SYSTEM_ACTOR_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    private final IncidentReportRepository incidentRepository;
    private final IncidentEvidenceRepository evidenceRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;

    public IncidentReviewServiceImpl(IncidentReportRepository incidentRepository,
            IncidentEvidenceRepository evidenceRepository,
            ApplicationEventPublisher eventPublisher,
            ObjectMapper objectMapper) {
        this.incidentRepository = incidentRepository;
        this.evidenceRepository = evidenceRepository;
        this.eventPublisher = eventPublisher;
        this.objectMapper = objectMapper;
    }

    @Override
    @Transactional
    public IncidentReportResponse acknowledgeIncident(UUID incidentId, UUID managerId) {
        IncidentReport report = getOrThrow(incidentId);
        if (report.getStatus() != IncidentStatus.OPEN && report.getStatus() != IncidentStatus.ESCALATED) {
            throw new AppException("INC_INVALID_STATE",
                    "Only OPEN or ESCALATED incidents can be acknowledged", HttpStatus.CONFLICT);
        }
        report.setStatus(IncidentStatus.ACKNOWLEDGED);
        report.setAcknowledgedBy(managerId);
        report.setAcknowledgedAt(Instant.now());
        IncidentReport saved = incidentRepository.save(report);
        return toDetailResponse(saved);
    }

    @Override
    @Transactional
    public IncidentReportResponse escalateIncident(UUID incidentId, EscalateIncidentRequest req, UUID managerId) {
        IncidentReport report = getOrThrow(incidentId);
        if (report.getStatus() == IncidentStatus.RESOLVED || report.getStatus() == IncidentStatus.CLOSED) {
            throw new AppException("INC_ALREADY_CLOSED",
                    "Cannot escalate a resolved or closed incident", HttpStatus.CONFLICT);
        }

        IncidentSeverity previousSeverity = report.getSeverity();
        if (!isHigherSeverity(previousSeverity, req.getNewSeverity())) {
            throw new AppException("INC-004",
                    "Leo thang không hợp lệ: chỉ được tăng mức độ nghiêm trọng", HttpStatus.CONFLICT);
        }

        report.setSeverity(req.getNewSeverity());
        report.setStatus(IncidentStatus.ESCALATED);
        IncidentReport saved = incidentRepository.save(report);

        eventPublisher.publishEvent(new IncidentEscalatedEvent(
                saved.getId(), saved.getTourId(),
                previousSeverity, req.getNewSeverity(),
                managerId, false, req.getReason(), Instant.now()));

        return toDetailResponse(saved);
    }

    @Override
    @Transactional
    public IncidentReportResponse resolveIncident(UUID incidentId, ResolveIncidentRequest req, UUID managerId) {
        IncidentReport report = getOrThrow(incidentId);
        if (report.getStatus() == IncidentStatus.RESOLVED || report.getStatus() == IncidentStatus.CLOSED) {
            throw new AppException("INC_ALREADY_RESOLVED", "Incident is already resolved", HttpStatus.CONFLICT);
        }

        report.setStatus(IncidentStatus.RESOLVED);
        report.setResolvedBy(managerId);
        report.setResolvedAt(Instant.now());
        report.setResolutionNote(req.getResolutionNote());
        IncidentReport saved = incidentRepository.save(report);

        eventPublisher.publishEvent(new IncidentResolvedEvent(
                saved.getId(), saved.getTourId(),
                managerId, req.getResolutionNote(), Instant.now()));

        return toDetailResponse(saved);
    }

    @Override
    public List<IncidentSummaryResponse> listIncidents(UUID tourId, IncidentStatus statusFilter) {
        List<IncidentReport> reports;
        if (tourId != null && statusFilter != null) {
            reports = incidentRepository.findByTourIdAndStatusOrderByCreatedAtDesc(tourId, statusFilter);
        } else if (tourId != null) {
            reports = incidentRepository.findByTourIdOrderByCreatedAtDesc(tourId);
        } else if (statusFilter != null) {
            reports = incidentRepository.findByStatusOrderByCreatedAtDesc(statusFilter);
        } else {
            reports = incidentRepository.findAllByOrderByCreatedAtDesc();
        }
        return reports.stream().map(this::toSummaryResponse).toList();
    }

    @Override
    public IncidentStatisticsResponse getStatistics(UUID tourId) {
        List<IncidentReport> all = tourId != null
                ? incidentRepository.findByTourIdOrderByCreatedAtDesc(tourId)
                : incidentRepository.findAllByOrderByCreatedAtDesc();

        Map<String, Long> byStatus = all.stream()
                .collect(Collectors.groupingBy(r -> r.getStatus().name(), Collectors.counting()));

        Map<String, Long> bySeverity = all.stream()
                .collect(Collectors.groupingBy(r -> r.getSeverity().name(), Collectors.counting()));

        Map<String, Long> byType = all.stream()
                .collect(Collectors.groupingBy(r -> r.getIncidentType().name(), Collectors.counting()));

        double avgResolutionMinutes = all.stream()
                .filter(r -> r.getResolvedAt() != null && r.getCreatedAt() != null)
                .mapToLong(r -> ChronoUnit.MINUTES.between(r.getCreatedAt(), r.getResolvedAt()))
                .average()
                .orElse(0.0);

        return new IncidentStatisticsResponse(all.size(), byStatus, bySeverity, byType, avgResolutionMinutes);
    }

    /**
     * Scheduled task — runs every 5 minutes to auto-escalate stale OPEN incidents (BR-102).
     *
     * <p>A SYSTEM actor ID is used so the audit trail clearly identifies
     * machine-triggered escalations vs. manual ones.</p>
     */
    @Override
    @Scheduled(fixedDelayString = "${incident.auto-escalate-check-ms:300000}")
    @Transactional
    public void autoEscalateStaleIncidents() {
        Instant cutoff = Instant.now().minus(autoEscalateMinutes, ChronoUnit.MINUTES);
        List<IncidentReport> stale = incidentRepository.findOpenIncidentsOlderThan(cutoff);

        for (IncidentReport report : stale) {
            IncidentSeverity previous = report.getSeverity();
            IncidentSeverity escalated = escalateOneSeverityLevel(previous);

            report.setSeverity(escalated);
            report.setStatus(IncidentStatus.ESCALATED);
            incidentRepository.save(report);

            log.warn("Auto-escalated incident {} from {} to {} (BR-102 timer)",
                    report.getId(), previous, escalated);

            eventPublisher.publishEvent(new IncidentEscalatedEvent(
                    report.getId(), report.getTourId(),
                    previous, escalated, SYSTEM_ACTOR_ID,
                    true, "Auto-escalated: no acknowledgement within " + autoEscalateMinutes + " minutes",
                    Instant.now()));
        }
    }

    /**
     * Increments severity by one level: LOW → MEDIUM → HIGH → CRITICAL (stays CRITICAL).
     */
    private IncidentSeverity escalateOneSeverityLevel(IncidentSeverity current) {
        return switch (current) {
            case LOW -> IncidentSeverity.MEDIUM;
            case MEDIUM -> IncidentSeverity.HIGH;
            case HIGH, CRITICAL -> IncidentSeverity.CRITICAL;
        };
    }

    private boolean isHigherSeverity(IncidentSeverity current, IncidentSeverity requested) {
        return severityRank(requested) > severityRank(current);
    }

    private int severityRank(IncidentSeverity severity) {
        return switch (severity) {
            case LOW -> 0;
            case MEDIUM -> 1;
            case HIGH -> 2;
            case CRITICAL -> 3;
        };
    }

    // ─── Private helpers ──────────────────────────────────────────────────────

    private IncidentReport getOrThrow(UUID id) {
        return incidentRepository.findById(id)
                .orElseThrow(() -> new AppException("INC_NOT_FOUND", "Incident not found", HttpStatus.NOT_FOUND));
    }

    private IncidentReportResponse toDetailResponse(IncidentReport r) {
        List<IncidentEvidence> evidences = evidenceRepository.findByIncidentIdOrderByUploadedAtAsc(r.getId());
        List<UUID> studentIds = deserializeIds(r.getAffectedStudentIds());
        return new IncidentReportResponse(
                r.getId(), r.getTourId(), r.getTourInstanceId(),
                r.getReporterId(), r.getReporterRole(),
                r.getIncidentType(), r.getSeverity(), r.getStatus(),
                r.getTitle(), r.getDescription(),
                r.getIncidentTime(), r.getLocationText(), r.getLatitude(), r.getLongitude(),
                studentIds, r.getLastCheckpointId(),
                r.getAcknowledgedBy(), r.getAcknowledgedAt(),
                r.getResolvedBy(), r.getResolvedAt(), r.getResolutionNote(),
                r.isOfflineCreated(),
                evidences.stream().map(e -> new IncidentEvidenceResponse(
                        e.getId(), e.getIncidentId(), e.getEvidenceType(),
                        e.getFileUrl(), e.getNoteContent(), e.getDescription(),
                        e.getUploadedBy(), e.getUploadedAt())).toList(),
                r.getCreatedAt(), r.getUpdatedAt());
    }

    private IncidentSummaryResponse toSummaryResponse(IncidentReport r) {
        return new IncidentSummaryResponse(
                r.getId(), r.getTourId(),
                r.getIncidentType(), r.getSeverity(), r.getStatus(),
                r.getTitle(), r.getIncidentTime(), r.getLocationText(),
                deserializeIds(r.getAffectedStudentIds()).size(),
                r.getCreatedAt(), r.getUpdatedAt());
    }

    private List<UUID> deserializeIds(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            List<String> raw = objectMapper.readValue(json, new TypeReference<List<String>>() {});
            return raw.stream().map(UUID::fromString).collect(Collectors.toList());
        } catch (Exception e) {
            return List.of();
        }
    }
}
