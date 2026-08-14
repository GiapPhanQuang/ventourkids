package com.ventourkids.features.incident.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.incident.dto.AttachEvidenceRequest;
import com.ventourkids.features.incident.dto.AffectedStudentRef;
import com.ventourkids.features.incident.dto.CreateIncidentRequest;
import com.ventourkids.features.incident.dto.IncidentEvidenceFileResponse;
import com.ventourkids.features.incident.dto.IncidentEvidenceResponse;
import com.ventourkids.features.incident.dto.IncidentReportResponse;
import com.ventourkids.features.incident.dto.IncidentSummaryResponse;
import com.ventourkids.features.incident.dto.MissingStudentRequest;
import com.ventourkids.features.incident.entity.IncidentEvidenceItem;
import com.ventourkids.features.incident.entity.IncidentReport;
import com.ventourkids.features.incident.entity.IncidentSeverity;
import com.ventourkids.features.incident.entity.IncidentStatus;
import com.ventourkids.features.incident.entity.IncidentType;
import com.ventourkids.features.incident.entity.ReporterRole;
import com.ventourkids.features.incident.event.IncidentCreatedEvent;
import com.ventourkids.features.incident.event.IncidentResolvedEvent;
import com.ventourkids.features.incident.event.MissingStudentEscalatedEvent;
import com.ventourkids.features.incident.repository.IncidentReportRepository;
import com.ventourkids.features.incident.service.IncidentTourContextResolver.TourContext;
import com.ventourkids.features.identity.entity.DocumentMetadata;
import com.ventourkids.features.media.service.MediaStorageService;
import com.ventourkids.features.roster.service.RosterStudentNameResolver;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Implementation of field-side incident operations (UC-INC-01, UC-INC-02, UC-EMG-01).
 *
 * <p>LOST_STUDENT reports auto-attach the latest tracker assignment snapshot
 * when a student or vehicle tracker is available.</p>
 */
@Service
public class IncidentServiceImpl implements IncidentService {

    private final IncidentReportRepository incidentRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;
    private final IncidentTourContextResolver tourContextResolver;
    private final IncidentDisplayContextService displayContextService;
    private final MediaStorageService mediaStorageService;
    private final TrackerAssignmentRepository trackerAssignmentRepository;
    private final IncidentAccessPolicyService accessPolicy;
    private final MissingStudentContextResolver missingStudentContextResolver;
    private final RosterStudentNameResolver rosterStudentNameResolver;

    public IncidentServiceImpl(IncidentReportRepository incidentRepository,
            ApplicationEventPublisher eventPublisher,
            ObjectMapper objectMapper,
            IncidentTourContextResolver tourContextResolver,
            IncidentDisplayContextService displayContextService,
            MediaStorageService mediaStorageService,
            TrackerAssignmentRepository trackerAssignmentRepository,
            IncidentAccessPolicyService accessPolicy,
            MissingStudentContextResolver missingStudentContextResolver,
            RosterStudentNameResolver rosterStudentNameResolver) {
        this.incidentRepository = incidentRepository;
        this.eventPublisher = eventPublisher;
        this.objectMapper = objectMapper;
        this.tourContextResolver = tourContextResolver;
        this.displayContextService = displayContextService;
        this.mediaStorageService = mediaStorageService;
        this.trackerAssignmentRepository = trackerAssignmentRepository;
        this.accessPolicy = accessPolicy;
        this.missingStudentContextResolver = missingStudentContextResolver;
        this.rosterStudentNameResolver = rosterStudentNameResolver;
    }

    @Override
    @Transactional
    public IncidentReportResponse createIncident(CreateIncidentRequest req, UUID actorId) {
        TourContext tour = tourContextResolver.resolve(req.getTourId(), req.getTourInstanceId());
        accessPolicy.assertCanCreateReportOnTour(actorId, tour);

        IncidentReport report = new IncidentReport();
        report.setTourId(tour.bookingId());
        report.setTourInstanceId(tour.operationPlanId());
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
        report.setEvidences(IncidentEvidenceSupport.fromRequests(req.getEvidences(), actorId));

        if (req.getAffectedStudentIds() != null && !req.getAffectedStudentIds().isEmpty()) {
            report.setAffectedStudentIds(serializeIds(req.getAffectedStudentIds()));
        }

        IncidentReport saved = incidentRepository.save(report);
        eventPublisher.publishEvent(new IncidentCreatedEvent(
                saved.getId(),
                saved.getTourId(),
                saved.getTourInstanceId(),
                saved.getIncidentType(),
                saved.getSeverity(),
                actorId,
                saved.getTitle(),
                deserializeIds(saved.getAffectedStudentIds()),
                Instant.now()));

        return toDetailResponse(saved);
    }

    @Override
    @Transactional
    public IncidentEvidenceResponse attachEvidence(UUID incidentId, AttachEvidenceRequest req, UUID actorId) {
        IncidentReport report = getReportOrThrow(incidentId);
        accessPolicy.assertCanReportOnTour(
                actorId, new TourContext(report.getTourId(), report.getTourInstanceId(), false));
        if (report.getStatus() == IncidentStatus.CLOSED) {
            throw new AppException("INC_ALREADY_CLOSED",
                    "Cannot attach evidence to a closed incident", HttpStatus.CONFLICT);
        }

        IncidentEvidenceItem item = IncidentEvidenceSupport.fromRequest(req, actorId);
        List<IncidentEvidenceItem> updated = IncidentEvidenceSupport.ensureMutable(report.getEvidences());
        updated.add(item);
        report.setEvidences(updated);
        incidentRepository.save(report);

        return IncidentEvidenceSupport.toResponses(
                incidentId,
                List.of(item),
                evidence -> IncidentEvidenceSupport.resolveFileUrl(evidence, mediaStorageService)).get(0);
    }

    @Override
    @Transactional
    public IncidentEvidenceFileResponse uploadEvidenceFile(UUID tourId, MultipartFile file, UUID actorId) {
        if (file == null || file.isEmpty()) {
            throw new AppException("INC_INVALID_FILE", "Evidence file is required", HttpStatus.BAD_REQUEST);
        }
        String contentType = file.getContentType();
        if (contentType == null || !contentType.toLowerCase().startsWith("image/")) {
            throw new AppException("INC_INVALID_FILE",
                    "Only image files are supported for incident evidence", HttpStatus.BAD_REQUEST);
        }
        TourContext tour = tourContextResolver.resolve(tourId, tourId);
        accessPolicy.assertCanReportOnTour(actorId, tour);
        UUID storageTourId = tour.operationPlanId() != null ? tour.operationPlanId() : tour.bookingId();
        try {
            byte[] bytes = file.getBytes();
            DocumentMetadata metadata = mediaStorageService.uploadTourMedia(
                    bytes, file.getOriginalFilename(), contentType, storageTourId);
            String fileUrl = mediaStorageService.generatePresignedGetUrl(metadata.getId());
            return new IncidentEvidenceFileResponse(metadata.getId(), fileUrl);
        } catch (IOException exception) {
            throw new AppException("INC_UPLOAD_FAILED",
                    "Failed to read evidence file", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @Override
    @Transactional
    public IncidentReportResponse handleMissingStudent(MissingStudentRequest req, UUID actorId) {
        TourContext tour = tourContextResolver.resolve(req.getTourId(), null);
        accessPolicy.assertCanCreateReportOnTour(actorId, tour);

        // UC-EMG-01: Create a LOST_STUDENT / CRITICAL incident with auto-attached context.
        IncidentReport report = new IncidentReport();
        report.setTourId(tour.bookingId());
        report.setTourInstanceId(tour.operationPlanId());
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
        Map<String, Object> operationalContext = new LinkedHashMap<>(missingStudentContextResolver.resolve(
                tour.operationPlanId(), req.getMissingStudentId()));
        report.setLocationText(resolveLastSeenLocation(req.getLastSeenDescription(), operationalContext));
        operationalContext.put("reporterLocation", reporterLocationSnapshot(req));
        report.setOperationalContextSnapshot(operationalContext);
        report.setLastCheckpointId(resolveSnapshotCheckpoint(operationalContext, req.getLastCheckpointId()));
        report.setLastTrackerSnapshot(writeSnapshot(operationalContext.get("studentTrackerLocation")));
        report.setOfflineCreated(req.isOfflineCreated());
        report.setEvidences(IncidentEvidenceSupport.emptyList());

        IncidentReport saved = incidentRepository.save(report);

        eventPublisher.publishEvent(new MissingStudentEscalatedEvent(
                saved.getId(), saved.getTourId(),
                req.getMissingStudentId(), actorId,
                saved.getLastCheckpointId(),
                saved.getLastTrackerSnapshot(),
                operationalContext.get("studentTrackerLocation") instanceof Map<?, ?> tracker
                        && "FOUND".equals(tracker.get("status")) ? "STUDENT_GPS" : "NONE",
                null,
                null,
                Instant.now()));

        return toDetailResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> previewMissingStudentContext(UUID tourId, UUID rosterStudentId, UUID actorId) {
        TourContext tour = tourContextResolver.resolve(tourId, null);
        accessPolicy.assertCanCreateReportOnTour(actorId, tour);
        return missingStudentContextResolver.resolve(tour.operationPlanId(), rosterStudentId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Map<String, Object>> listMissingStudentCandidates(UUID tourId, UUID actorId) {
        TourContext tour = tourContextResolver.resolve(tourId, null);
        accessPolicy.assertCanCreateReportOnTour(actorId, tour);
        return missingStudentContextResolver.listCandidates(tour.operationPlanId());
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> getMissingStudentSnapshot(UUID incidentId, UUID actorId) {
        IncidentReport report = getReportOrThrow(incidentId);
        if (report.getIncidentType() != IncidentType.LOST_STUDENT) {
            throw new AppException("INC_CONTEXT_NOT_AVAILABLE", "Operational context is only available for missing-student incidents", HttpStatus.NOT_FOUND);
        }
        accessPolicy.assertCanViewIncident(actorId, report);
        accessPolicy.assertCanViewActiveMissingStudentContext(actorId, report);
        Map<String, Object> snapshot = report.getOperationalContextSnapshot();
        if (snapshot == null || snapshot.isEmpty()) {
            return Map.of();
        }
        Map<String, Object> response = new LinkedHashMap<>(snapshot);
        UUID rosterStudentId = response.get("rosterStudentId") instanceof UUID value ? value : null;
        if (rosterStudentId != null) {
            String displayName = rosterStudentNameResolver
                    .resolveByRosterStudentIds(List.of(rosterStudentId))
                    .get(rosterStudentId);
            if (displayName != null && !displayName.isBlank()) {
                response.put("studentDisplayName", displayName);
            }
        }
        return response;
    }

    @Override
    public IncidentReportResponse getIncidentById(UUID incidentId, UUID actorId) {
        IncidentReport report = getReportOrThrow(incidentId);
        accessPolicy.assertCanViewIncident(actorId, report);
        boolean includeLiveContext = true;
        if (report.getIncidentType() == IncidentType.LOST_STUDENT
                && report.getOperationalContextSnapshot() != null
                && !report.getOperationalContextSnapshot().isEmpty()) {
            if (accessPolicy.canViewActiveMissingStudentContext(actorId, report)) {
                includeLiveContext = true;
            } else if (accessPolicy.isSchoolTourViewer(
                    actorId, report.getTourInstanceId(), report.getTourId())) {
                // School observers may view the report but not live missing-student context.
                includeLiveContext = false;
            } else {
                accessPolicy.assertCanViewActiveMissingStudentContext(actorId, report);
            }
        }
        IncidentReportResponse response = toDetailResponse(report);
        if (!includeLiveContext) {
            return new IncidentReportResponse(
                    response.id(),
                    response.tourId(),
                    response.tourInstanceId(),
                    response.reporterId(),
                    response.reporterRole(),
                    response.tourName(),
                    response.schoolName(),
                    response.reporterName(),
                    response.incidentType(),
                    response.severity(),
                    response.status(),
                    response.title(),
                    response.description(),
                    response.incidentTime(),
                    response.locationText(),
                    response.latitude(),
                    response.longitude(),
                    response.affectedStudentIds(),
                    response.affectedStudents(),
                    response.lastCheckpointId(),
                    response.acknowledgedBy(),
                    response.acknowledgedAt(),
                    response.resolvedBy(),
                    response.resolvedAt(),
                    response.resolutionNote(),
                    response.offlineCreated(),
                    response.evidences(),
                    null,
                    response.createdAt(),
                    response.updatedAt());
        }
        return response;
    }

    @Override
    public List<IncidentSummaryResponse> getIncidentsByTour(
            UUID tourId, IncidentStatus statusFilter, UUID actorId) {
        TourContext tour = tourContextResolver.resolve(tourId, null);
        accessPolicy.assertCanViewTour(actorId, tour);
        List<IncidentReport> reports = tour.incomingWasOperationPlan() && tour.operationPlanId() != null
                ? listByOperationPlan(tour.operationPlanId(), statusFilter)
                : listByBooking(tour.bookingId(), statusFilter);
        return reports.stream().map(this::toSummaryResponse).toList();
    }

    private List<IncidentReport> listByOperationPlan(UUID operationPlanId, IncidentStatus statusFilter) {
        return statusFilter != null
                ? incidentRepository.findByTourInstanceIdAndStatusOrderByCreatedAtDesc(operationPlanId, statusFilter)
                : incidentRepository.findByTourInstanceIdOrderByCreatedAtDesc(operationPlanId);
    }

    private List<IncidentReport> listByBooking(UUID bookingId, IncidentStatus statusFilter) {
        return statusFilter != null
                ? incidentRepository.findByTourIdAndStatusOrderByCreatedAtDesc(bookingId, statusFilter)
                : incidentRepository.findByTourIdOrderByCreatedAtDesc(bookingId);
    }

    @Override
    public List<IncidentSummaryResponse> getIncidentsByReporter(UUID reporterId) {
        return incidentRepository.findByReporterIdOrderByCreatedAtDesc(reporterId)
                .stream().map(this::toSummaryResponse).toList();
    }

    @Override
    public List<IncidentSummaryResponse> getIncidentsByStudent(UUID studentId, UUID requestingParentId) {
        accessPolicy.assertParentLinkedToStudent(requestingParentId, studentId, null);
        return incidentRepository.findByAffectedStudentId(studentId.toString())
                .stream().map(this::toSummaryResponse).toList();
    }

    @Override
    @Transactional
    public IncidentReportResponse resolveFieldIncident(UUID incidentId, String resolutionNote, UUID actorId) {
        String note = requireResolutionNote(resolutionNote);
        IncidentReport report = getReportOrThrow(incidentId);
        accessPolicy.assertCanFieldResolve(actorId, report);
        if (report.getStatus() == IncidentStatus.CLOSED) {
            throw new AppException("INC_ALREADY_CLOSED",
                    "Cannot resolve a closed incident", HttpStatus.CONFLICT);
        }
        if (report.getStatus() == IncidentStatus.RESOLVED) {
            throw new AppException("INC_ALREADY_RESOLVED",
                    "Incident is already resolved", HttpStatus.CONFLICT);
        }

        report.setStatus(IncidentStatus.RESOLVED);
        report.setResolvedBy(actorId);
        report.setResolvedAt(Instant.now());
        report.setResolutionNote(note);
        IncidentReport saved = incidentRepository.save(report);

        eventPublisher.publishEvent(new IncidentResolvedEvent(
                saved.getId(), saved.getTourId(), actorId, note, Instant.now()));

        return toDetailResponse(saved);
    }

    @Override
    @Transactional
    public void archiveIncidentsForCompletedPlan(UUID operationPlanId, UUID bookingId) {
        Set<UUID> seen = new LinkedHashSet<>();
        List<IncidentReport> reports = new ArrayList<>();
        if (operationPlanId != null) {
            reports.addAll(incidentRepository.findByTourInstanceIdOrderByCreatedAtDesc(operationPlanId));
            reports.addAll(incidentRepository.findByTourIdOrderByCreatedAtDesc(operationPlanId));
        }
        if (bookingId != null) {
            reports.addAll(incidentRepository.findByTourIdOrderByCreatedAtDesc(bookingId));
        }
        for (IncidentReport report : reports) {
            if (report.getId() == null || !seen.add(report.getId())) {
                continue;
            }
            if (report.getStatus() == IncidentStatus.CLOSED) {
                continue;
            }
            report.setStatus(IncidentStatus.CLOSED);
            incidentRepository.save(report);
        }
    }

    // ─── Private helpers ──────────────────────────────────────────────────────

    private IncidentReport getReportOrThrow(UUID id) {
        return incidentRepository.findById(id)
                .orElseThrow(() -> new AppException("INC_NOT_FOUND", "Incident not found", HttpStatus.NOT_FOUND));
    }

    private static String requireResolutionNote(String resolutionNote) {
        if (resolutionNote == null || resolutionNote.isBlank()) {
            throw new AppException("INC_NOTE_REQUIRED", "Resolution note is required", HttpStatus.BAD_REQUEST);
        }
        String note = resolutionNote.trim();
        if (note.length() < 10 || note.length() > 3000) {
            throw new AppException("INC_NOTE_REQUIRED",
                    "Resolution note must be between 10 and 3000 characters", HttpStatus.BAD_REQUEST);
        }
        return note;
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

        Optional<TrackerAssignment> assignment = Optional.empty();
        if ("STUDENT_GPS".equals(trackerType)) {
            snapshot.put("studentDeviceId", req.getStudentDeviceId());
            assignment = trackerAssignmentRepository.findByRosterStudentIdAndActiveTrue(req.getMissingStudentId());
        } else if ("VEHICLE_GPS".equals(trackerType)) {
            snapshot.put("vehicleId", req.getVehicleId());
            if (req.getVehicleId() != null) {
                assignment = trackerAssignmentRepository.findByOperationVehicleIdAndActiveTrue(req.getVehicleId())
                        .stream()
                        .findFirst();
            }
        }

        if (assignment.isPresent()) {
            appendTrackerAssignmentSnapshot(snapshot, assignment.get());
        } else if ("STUDENT_GPS".equals(trackerType)) {
            snapshot.put("lookupStatus", "STUDENT_TRACKER_NOT_FOUND");
        } else if ("VEHICLE_GPS".equals(trackerType)) {
            snapshot.put("lookupStatus", req.getVehicleId() == null
                    ? "VEHICLE_ID_NOT_PROVIDED"
                    : "VEHICLE_TRACKER_NOT_FOUND");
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

    private void appendTrackerAssignmentSnapshot(Map<String, Object> snapshot, TrackerAssignment assignment) {
        snapshot.put("lookupStatus", "FOUND");
        snapshot.put("assignmentId", assignment.getId());
        snapshot.put("deviceId", assignment.getDeviceId());
        snapshot.put("operationPlanId", assignment.getOperationPlanId());
        snapshot.put("operationVehicleId", assignment.getOperationVehicleId());
        snapshot.put("rosterStudentId", assignment.getRosterStudentId());
        snapshot.put("targetType", assignment.getTargetType());
        snapshot.put("targetId", assignment.getTargetId());
        snapshot.put("assignmentVersion", assignment.getVersion());
        snapshot.put("assignmentUpdatedAt", assignment.getUpdatedAt());
        snapshot.put("lastLocation", parseTrackerLastLocation(assignment.getLastLocation()));
    }

    private Object parseTrackerLastLocation(String lastLocationJson) {
        if (lastLocationJson == null || lastLocationJson.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(lastLocationJson, Object.class);
        } catch (Exception ignored) {
            return Map.of("raw", lastLocationJson);
        }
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

    private Map<String, Object> reporterLocationSnapshot(MissingStudentRequest req) {
        if (req.getReporterLatitude() == null || req.getReporterLongitude() == null) {
            return Map.of("status", "NOT_SHARED");
        }
        return Map.of("status", "SHARED", "latitude", req.getReporterLatitude(),
                "longitude", req.getReporterLongitude(), "capturedAt", Instant.now().toString());
    }

    private static String resolveLastSeenLocation(String reportedDescription, Map<String, Object> snapshot) {
        if (reportedDescription != null && !reportedDescription.isBlank()) return reportedDescription.trim();
        Object attendanceValue = snapshot.get("lastAttendance");
        if (attendanceValue instanceof Map<?, ?> attendance) {
            Object checkpointName = attendance.get("checkpointName");
            if (checkpointName != null && !checkpointName.toString().isBlank()) {
                return "Theo điểm danh cuối tại " + checkpointName.toString().trim();
            }
        }
        return "Chưa xác định; cần xác minh tại hiện trường";
    }

    private UUID resolveSnapshotCheckpoint(Map<String, Object> context, UUID fallback) {
        Object attendance = context.get("lastAttendance");
        if (attendance instanceof Map<?, ?> map && map.get("checkpointId") instanceof UUID checkpointId) {
            return checkpointId;
        }
        return fallback;
    }

    private String writeSnapshot(Object value) {
        try {
            return objectMapper.writeValueAsString(value == null ? Map.of("status", "NOT_AVAILABLE") : value);
        } catch (JsonProcessingException exception) {
            return "{\"status\":\"SNAPSHOT_SERIALIZATION_FAILED\"}";
        }
    }

    private IncidentReportResponse toDetailResponse(IncidentReport r) {
        IncidentDisplayContextService.TourDisplay tour =
                displayContextService.resolveTour(r.getTourId(), r.getTourInstanceId());
        List<UUID> studentIds = deserializeIds(r.getAffectedStudentIds());
        List<AffectedStudentRef> affectedStudents = displayContextService.resolveAffectedStudents(
                studentIds, r.getOperationalContextSnapshot());
        return new IncidentReportResponse(
                r.getId(), r.getTourId(), r.getTourInstanceId(),
                r.getReporterId(), r.getReporterRole(),
                tour.tourName(), tour.schoolName(),
                displayContextService.resolveReporterName(r.getReporterId()),
                r.getIncidentType(), r.getSeverity(), r.getStatus(),
                r.getTitle(), r.getDescription(),
                r.getIncidentTime(), r.getLocationText(), r.getLatitude(), r.getLongitude(),
                studentIds,
                affectedStudents,
                r.getLastCheckpointId(),
                r.getAcknowledgedBy(), r.getAcknowledgedAt(),
                r.getResolvedBy(), r.getResolvedAt(), r.getResolutionNote(),
                r.isOfflineCreated(),
                IncidentEvidenceSupport.toResponses(
                        r.getId(),
                        r.getEvidences(),
                        item -> IncidentEvidenceSupport.resolveFileUrl(item, mediaStorageService)),
                r.getOperationalContextSnapshot(),
                r.getCreatedAt(), r.getUpdatedAt());
    }

    private IncidentSummaryResponse toSummaryResponse(IncidentReport r) {
        IncidentDisplayContextService.TourDisplay tour =
                displayContextService.resolveTour(r.getTourId(), r.getTourInstanceId());
        return new IncidentSummaryResponse(
                r.getId(), r.getTourId(), r.getTourInstanceId(),
                r.getIncidentType(), r.getSeverity(), r.getStatus(),
                r.getTitle(), r.getIncidentTime(), r.getLocationText(),
                countAffectedStudents(r.getAffectedStudentIds()),
                tour.tourName(), tour.schoolName(),
                displayContextService.resolveReporterName(r.getReporterId()),
                r.getReporterRole(),
                r.getCreatedAt(), r.getUpdatedAt());
    }
}
