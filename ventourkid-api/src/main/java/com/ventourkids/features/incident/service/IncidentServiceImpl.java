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
 * <p>LOST_STUDENT reports auto-attach the latest guide-phone telemetry snapshot
 * for the student's assigned vehicle when available.</p>
 */
@Service
public class IncidentServiceImpl implements IncidentService {

    private final IncidentReportRepository incidentRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;
    private final IncidentTourContextResolver tourContextResolver;
    private final IncidentDisplayContextService displayContextService;
    private final MediaStorageService mediaStorageService;
    private final IncidentAccessPolicyService accessPolicy;
    private final MissingStudentContextResolver missingStudentContextResolver;
    private final RosterStudentNameResolver rosterStudentNameResolver;
    private final MissingStudentPhoneTreeResolver missingStudentPhoneTreeResolver;

    public IncidentServiceImpl(IncidentReportRepository incidentRepository,
            ApplicationEventPublisher eventPublisher,
            ObjectMapper objectMapper,
            IncidentTourContextResolver tourContextResolver,
            IncidentDisplayContextService displayContextService,
            MediaStorageService mediaStorageService,
            IncidentAccessPolicyService accessPolicy,
            MissingStudentContextResolver missingStudentContextResolver,
            RosterStudentNameResolver rosterStudentNameResolver,
            MissingStudentPhoneTreeResolver missingStudentPhoneTreeResolver) {
        this.incidentRepository = incidentRepository;
        this.eventPublisher = eventPublisher;
        this.objectMapper = objectMapper;
        this.tourContextResolver = tourContextResolver;
        this.displayContextService = displayContextService;
        this.mediaStorageService = mediaStorageService;
        this.accessPolicy = accessPolicy;
        this.missingStudentContextResolver = missingStudentContextResolver;
        this.rosterStudentNameResolver = rosterStudentNameResolver;
        this.missingStudentPhoneTreeResolver = missingStudentPhoneTreeResolver;
    }

    @Override
    @Transactional
    public IncidentReportResponse createIncident(CreateIncidentRequest req, UUID actorId) {
        if (req.getIncidentType() == IncidentType.LOST_STUDENT) {
            throw new AppException(
                    "INC_USE_MISSING_STUDENT_FLOW",
                    "Mất học sinh phải báo qua luồng khẩn cấp /incidents/missing-student, không tạo ở form sự cố thường",
                    HttpStatus.BAD_REQUEST);
        }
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
        requireMissingStudentSop(req);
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
        operationalContext.put("fieldSop", buildFieldSop(req));
        operationalContext.put("phoneTree", missingStudentPhoneTreeResolver.resolve(tour.operationPlanId()));
        operationalContext.put("searchMapAllowed", true);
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
                resolveEscalationTrackerType(operationalContext),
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
        boolean parentViewer = accessPolicy.isParentRestrictedViewer();
        boolean schoolViewer = accessPolicy.isSchoolTourViewer(
                actorId, report.getTourInstanceId(), report.getTourId());
        if (report.getIncidentType() == IncidentType.LOST_STUDENT
                && report.getOperationalContextSnapshot() != null
                && !report.getOperationalContextSnapshot().isEmpty()) {
            if (accessPolicy.canViewActiveMissingStudentContext(actorId, report)) {
                includeLiveContext = true;
            } else if (schoolViewer || parentViewer) {
                includeLiveContext = false;
            } else {
                accessPolicy.assertCanViewActiveMissingStudentContext(actorId, report);
            }
        }
        IncidentReportResponse response = toDetailResponse(report);
        if (parentViewer) {
            return response.withoutCoordinates(
                    null, "Đoàn đang xác minh. Nhà trường sẽ liên hệ phụ huynh theo cây điện thoại.");
        }
        if (!includeLiveContext) {
            return response.withoutCoordinates(schoolSummarySnapshot(report), response.locationText());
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
        if (accessPolicy.isParentRestrictedViewer()) {
            reports = reports.stream()
                    .filter(report -> accessPolicy.isVisibleOnParentTourList(actorId, report))
                    .toList();
        }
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
    private String resolveEscalationTrackerType(Map<String, Object> operationalContext) {
        Object location = operationalContext.get("studentTrackerLocation");
        if (!(location instanceof Map<?, ?> tracker) || !"FOUND".equals(tracker.get("status"))) {
            return "NONE";
        }
        Object type = tracker.get("locationType");
        if (type != null && "GUIDE_PHONE".equalsIgnoreCase(type.toString())) {
            // Guide-phone is not a student tracker; do not treat it as search telemetry.
            return "NONE";
        }
        return "VEHICLE_GPS";
    }

    private String buildMissingStudentTrackerSnapshot(MissingStudentRequest req) {
        String trackerType = normalizeTrackerType(req.getTrackerType());

        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("trackerType", trackerType);
        snapshot.put("source", trackerSource(trackerType));
        buildIncidentResponse(req, snapshot, trackerType);

        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException e) {
            return "{\"trackerType\":\"" + trackerType + "\",\"lookupStatus\":\"SNAPSHOT_SERIALIZATION_FAILED\"}";
        }
    }

    private void buildIncidentResponse(MissingStudentRequest req, Map<String, Object> snapshot, String trackerType) {
        snapshot.put("tourId", req.getTourId());
        snapshot.put("missingStudentId", req.getMissingStudentId());
        snapshot.put("lastCheckpointId", req.getLastCheckpointId());
        snapshot.put("reporterLatitude", req.getReporterLatitude());
        snapshot.put("reporterLongitude", req.getReporterLongitude());
        snapshot.put("reportedAt", Instant.now().toString());

        if ("GUIDE_PHONE".equals(trackerType) || "VEHICLE_GPS".equals(trackerType)) {
            snapshot.put("vehicleId", req.getVehicleId());
            if (req.getVehicleId() == null) {
                snapshot.put("lookupStatus", "VEHICLE_ID_NOT_PROVIDED");
            }
        } else {
            snapshot.put("lookupStatus", "NO_TRACKER_AVAILABLE");
        }
    }

    private String normalizeTrackerType(String trackerType) {
        if (trackerType == null || trackerType.isBlank()) {
            return "NONE";
        }

        return switch (trackerType.trim().toUpperCase(Locale.ROOT)) {
            case "GUIDE_PHONE", "TOUR_GUIDE" -> "GUIDE_PHONE";
            case "VEHICLE_GPS", "VEHICLE" -> "VEHICLE_GPS";
            default -> "NONE";
        };
    }

    private String trackerSource(String trackerType) {
        return switch (trackerType) {
            case "GUIDE_PHONE" -> "GUIDE_PHONE";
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

    private Map<String, Object> reporterLocationSnapshot(MissingStudentRequest req) {
        if (req.getReporterLatitude() == null || req.getReporterLongitude() == null) {
            return Map.of("status", "NOT_SHARED");
        }
        return Map.of("status", "SHARED", "latitude", req.getReporterLatitude(),
                "longitude", req.getReporterLongitude(), "capturedAt", Instant.now().toString());
    }

    private static void requireMissingStudentSop(MissingStudentRequest req) {
        if (req.getLastSeenDescription() == null || req.getLastSeenDescription().isBlank()) {
            throw new AppException("INC_SOP_LAST_SEEN_REQUIRED",
                    "Phải ghi chỗ nhìn thấy học sinh lần cuối", HttpStatus.BAD_REQUEST);
        }
        if (req.getWitnessName() == null || req.getWitnessName().isBlank()) {
            throw new AppException("INC_SOP_WITNESS_REQUIRED",
                    "Phải ghi người chứng kiến / ai thấy lần cuối", HttpStatus.BAD_REQUEST);
        }
    }

    private static Map<String, Object> buildFieldSop(MissingStudentRequest req) {
        Instant now = Instant.now();
        Map<String, Object> sop = new LinkedHashMap<>();
        sop.put("lastSeenPlace", req.getLastSeenDescription().trim());
        sop.put("witnessName", req.getWitnessName().trim());
        sop.put("schoolCalled", req.isSchoolCalled());
        sop.put("schoolCalledAt", req.isSchoolCalled() ? now.toString() : null);
        sop.put("parentsCalled", req.isParentsCalled());
        sop.put("parentsCalledAt", req.isParentsCalled() ? now.toString() : null);
        return sop;
    }

    private static Map<String, Object> schoolSummarySnapshot(IncidentReport report) {
        Map<String, Object> snapshot = report.getOperationalContextSnapshot();
        if (snapshot == null || snapshot.isEmpty()) {
            return Map.of();
        }
        Map<String, Object> summary = new LinkedHashMap<>();
        Object sop = snapshot.get("fieldSop");
        if (sop != null) {
            summary.put("fieldSop", sop);
        }
        if (snapshot.get("studentDisplayName") != null) {
            summary.put("studentDisplayName", snapshot.get("studentDisplayName"));
        }
        if (snapshot.get("rosterStudentId") != null) {
            summary.put("rosterStudentId", snapshot.get("rosterStudentId"));
        }
        summary.put("searchMapAllowed", false);
        return summary;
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
