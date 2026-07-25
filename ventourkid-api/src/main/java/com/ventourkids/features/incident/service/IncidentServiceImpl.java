package com.ventourkids.features.incident.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.incident.dto.AttachEvidenceRequest;
import com.ventourkids.features.incident.dto.CreateIncidentRequest;
import com.ventourkids.features.incident.dto.IncidentEvidenceResponse;
import com.ventourkids.features.incident.dto.IncidentReportResponse;
import com.ventourkids.features.incident.dto.IncidentSummaryResponse;
import com.ventourkids.features.incident.dto.MissingStudentRequest;
import com.ventourkids.features.incident.entity.IncidentEvidence;
import com.ventourkids.features.incident.entity.IncidentReport;
import com.ventourkids.features.incident.entity.IncidentSeverity;
import com.ventourkids.features.incident.entity.IncidentStatus;
import com.ventourkids.features.incident.entity.IncidentType;
import com.ventourkids.features.incident.entity.ReporterRole;
import com.ventourkids.features.incident.event.IncidentCreatedEvent;
import com.ventourkids.features.incident.event.MissingStudentEscalatedEvent;
import com.ventourkids.features.incident.repository.IncidentEvidenceRepository;
import com.ventourkids.features.incident.repository.IncidentReportRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Implementation of field-side incident operations (UC-INC-01, UC-INC-02, UC-EMG-01).
 *
 * <p>TODO (Phase 4): Wire in Tracker and Checkpoint cross-context lookups
 * for auto-attach on LOST_STUDENT incidents when those APIs are available.</p>
 */
@Service
public class IncidentServiceImpl implements IncidentService {

    private final IncidentReportRepository incidentRepository;
    private final IncidentEvidenceRepository evidenceRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;

    public IncidentServiceImpl(IncidentReportRepository incidentRepository,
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
    public IncidentReportResponse createIncident(CreateIncidentRequest req, UUID actorId) {
        IncidentReport report = new IncidentReport();
        report.setTourId(req.getTourId());
        report.setTourInstanceId(req.getTourInstanceId());
        report.setReporterId(actorId);
        report.setReporterRole(req.getReporterRole());
        report.setIncidentType(req.getIncidentType());
        report.setSeverity(req.getSeverity());
        report.setTitle(req.getTitle());
        report.setDescription(req.getDescription());
        report.setIncidentTime(req.getIncidentTime());
        report.setLocationText(req.getLocationText());
        report.setLatitude(req.getLatitude());
        report.setLongitude(req.getLongitude());
        report.setOfflineCreated(req.isOfflineCreated());

        if (req.getAffectedStudentIds() != null && !req.getAffectedStudentIds().isEmpty()) {
            report.setAffectedStudentIds(serializeIds(req.getAffectedStudentIds()));
        }

        IncidentReport saved = incidentRepository.save(report);
        eventPublisher.publishEvent(new IncidentCreatedEvent(
                saved.getId(), saved.getTourId(),
                saved.getIncidentType(), saved.getSeverity(),
                actorId, Instant.now()));

        return toDetailResponse(saved, List.of());
    }

    @Override
    @Transactional
    public IncidentEvidenceResponse attachEvidence(UUID incidentId, AttachEvidenceRequest req, UUID actorId) {
        IncidentReport report = getReportOrThrow(incidentId);
        if (report.getStatus() == IncidentStatus.CLOSED) {
            throw new AppException("INC_ALREADY_CLOSED",
                    "Cannot attach evidence to a closed incident", HttpStatus.CONFLICT);
        }

        IncidentEvidence evidence = new IncidentEvidence();
        evidence.setIncidentId(incidentId);
        evidence.setEvidenceType(req.getEvidenceType());
        evidence.setFileUrl(req.getFileUrl());
        evidence.setNoteContent(req.getNoteContent());
        evidence.setDescription(req.getDescription());
        evidence.setUploadedBy(actorId);

        IncidentEvidence saved = evidenceRepository.save(evidence);
        return toEvidenceResponse(saved);
    }

    @Override
    @Transactional
    public IncidentReportResponse handleMissingStudent(MissingStudentRequest req, UUID actorId) {
        // UC-EMG-01: Create a LOST_STUDENT / CRITICAL incident with auto-attached context.
        IncidentReport report = new IncidentReport();
        report.setTourId(req.getTourId());
        report.setReporterId(actorId);
        // Reporter role inferred from context — default to TOUR_GUIDE for EMG path.
        report.setReporterRole(ReporterRole.TOUR_GUIDE);
        report.setIncidentType(IncidentType.LOST_STUDENT);
        report.setSeverity(IncidentSeverity.CRITICAL);
        report.setTitle("⚠ Mất liên lạc học sinh");
        report.setDescription(req.getLastSeenDescription());
        report.setIncidentTime(Instant.now());
        report.setLatitude(req.getReporterLatitude());
        report.setLongitude(req.getReporterLongitude());
        report.setAffectedStudentIds(serializeIds(List.of(req.getMissingStudentId())));
        report.setLastCheckpointId(req.getLastCheckpointId());
        report.setLastTrackerSnapshot(buildMissingStudentTrackerSnapshot(req));
        report.setOfflineCreated(req.isOfflineCreated());

        // TODO (Phase 4): replace the placeholder telemetry envelope with
        // live Tracker/Checkpoint service lookups when those APIs are available.

        IncidentReport saved = incidentRepository.save(report);

        eventPublisher.publishEvent(new MissingStudentEscalatedEvent(
                saved.getId(), saved.getTourId(),
                req.getMissingStudentId(), actorId,
                saved.getLastCheckpointId(),
                saved.getLastTrackerSnapshot(),
                normalizeTrackerType(req.getTrackerType()),
                req.getVehicleId(),
                req.getStudentDeviceId(),
                Instant.now()));

        return toDetailResponse(saved, List.of());
    }

    @Override
    public IncidentReportResponse getIncidentById(UUID incidentId, UUID actorId) {
        IncidentReport report = getReportOrThrow(incidentId);
        List<IncidentEvidence> evidences = evidenceRepository.findByIncidentIdOrderByUploadedAtAsc(incidentId);
        return toDetailResponse(report, evidences);
    }

    @Override
    public List<IncidentSummaryResponse> getIncidentsByTour(UUID tourId, IncidentStatus statusFilter) {
        List<IncidentReport> reports = statusFilter != null
                ? incidentRepository.findByTourIdAndStatusOrderByCreatedAtDesc(tourId, statusFilter)
                : incidentRepository.findByTourIdOrderByCreatedAtDesc(tourId);
        return reports.stream().map(this::toSummaryResponse).toList();
    }

    @Override
    public List<IncidentSummaryResponse> getIncidentsByReporter(UUID reporterId) {
        return incidentRepository.findByReporterIdOrderByCreatedAtDesc(reporterId)
                .stream().map(this::toSummaryResponse).toList();
    }

    @Override
    public List<IncidentSummaryResponse> getIncidentsByStudent(UUID studentId, UUID requestingParentId) {
        // TODO: validate that requestingParentId is actually linked to studentId (UC-PAR-09, BR-59).
        return incidentRepository.findByAffectedStudentId(studentId.toString())
                .stream().map(this::toSummaryResponse).toList();
    }

    // ─── Private helpers ──────────────────────────────────────────────────────

    private IncidentReport getReportOrThrow(UUID id) {
        return incidentRepository.findById(id)
                .orElseThrow(() -> new AppException("INC_NOT_FOUND", "Incident not found", HttpStatus.NOT_FOUND));
    }

    private String serializeIds(List<UUID> ids) {
        try {
            return objectMapper.writeValueAsString(ids);
        } catch (JsonProcessingException e) {
            return "[]";
        }
    }

    private String buildMissingStudentTrackerSnapshot(MissingStudentRequest req) {
        String trackerType = normalizeTrackerType(req.getTrackerType());

        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("trackerType", trackerType);
        snapshot.put("source", trackerSource(trackerType));
        snapshot.put("tourId", req.getTourId());
        snapshot.put("missingStudentId", req.getMissingStudentId());
        snapshot.put("lastCheckpointId", req.getLastCheckpointId());
        snapshot.put("reporterLatitude", req.getReporterLatitude());
        snapshot.put("reporterLongitude", req.getReporterLongitude());
        snapshot.put("reportedAt", Instant.now().toString());

        if ("STUDENT_GPS".equals(trackerType)) {
            snapshot.put("studentDeviceId", req.getStudentDeviceId());
            snapshot.put("lookupStatus", req.getStudentDeviceId() == null
                    ? "DEVICE_ID_NOT_PROVIDED"
                    : "PENDING_TRACKER_MODULE");
        } else if ("VEHICLE_GPS".equals(trackerType)) {
            snapshot.put("vehicleId", req.getVehicleId());
            snapshot.put("lookupStatus", req.getVehicleId() == null
                    ? "VEHICLE_ID_NOT_PROVIDED"
                    : "PENDING_TRACKER_MODULE");
        } else {
            snapshot.put("lookupStatus", "NO_TRACKER_AVAILABLE");
        }

        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException e) {
            return "{\"trackerType\":\"" + trackerType + "\",\"lookupStatus\":\"SNAPSHOT_SERIALIZATION_FAILED\"}";
        }
    }

    private String normalizeTrackerType(String trackerType) {
        if (trackerType == null || trackerType.isBlank()) {
            return "NONE";
        }

        return switch (trackerType.trim().toUpperCase(Locale.ROOT)) {
            case "STUDENT_GPS", "STUDENT_DEVICE" -> "STUDENT_GPS";
            case "VEHICLE_GPS", "VEHICLE" -> "VEHICLE_GPS";
            default -> "NONE";
        };
    }

    private String trackerSource(String trackerType) {
        return switch (trackerType) {
            case "STUDENT_GPS" -> "STUDENT_DEVICE";
            case "VEHICLE_GPS" -> "VEHICLE";
            default -> "NONE";
        };
    }

    @SuppressWarnings("unchecked")
    private List<UUID> deserializeIds(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            List<String> raw = objectMapper.readValue(json, List.class);
            return raw.stream().map(UUID::fromString).collect(Collectors.toList());
        } catch (Exception e) {
            return List.of();
        }
    }

    private int countAffectedStudents(String json) {
        return deserializeIds(json).size();
    }

    private IncidentReportResponse toDetailResponse(IncidentReport r, List<IncidentEvidence> evidences) {
        return new IncidentReportResponse(
                r.getId(), r.getTourId(), r.getTourInstanceId(),
                r.getReporterId(), r.getReporterRole(),
                r.getIncidentType(), r.getSeverity(), r.getStatus(),
                r.getTitle(), r.getDescription(),
                r.getIncidentTime(), r.getLocationText(), r.getLatitude(), r.getLongitude(),
                deserializeIds(r.getAffectedStudentIds()),
                r.getLastCheckpointId(),
                r.getAcknowledgedBy(), r.getAcknowledgedAt(),
                r.getResolvedBy(), r.getResolvedAt(), r.getResolutionNote(),
                r.isOfflineCreated(),
                evidences.stream().map(this::toEvidenceResponse).toList(),
                r.getCreatedAt(), r.getUpdatedAt());
    }

    private IncidentSummaryResponse toSummaryResponse(IncidentReport r) {
        return new IncidentSummaryResponse(
                r.getId(), r.getTourId(),
                r.getIncidentType(), r.getSeverity(), r.getStatus(),
                r.getTitle(), r.getIncidentTime(), r.getLocationText(),
                countAffectedStudents(r.getAffectedStudentIds()),
                r.getCreatedAt(), r.getUpdatedAt());
    }

    private IncidentEvidenceResponse toEvidenceResponse(IncidentEvidence e) {
        return new IncidentEvidenceResponse(
                e.getId(), e.getIncidentId(), e.getEvidenceType(),
                e.getFileUrl(), e.getNoteContent(), e.getDescription(),
                e.getUploadedBy(), e.getUploadedAt());
    }
}
