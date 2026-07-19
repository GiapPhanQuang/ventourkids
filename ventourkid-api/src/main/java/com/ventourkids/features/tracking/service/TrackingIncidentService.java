package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.features.tracking.dto.CreateTrackingIncidentRequest;
import com.ventourkids.features.tracking.dto.IncidentSnapshotDto;
import com.ventourkids.features.tracking.dto.TrackingIncidentDto;
import com.ventourkids.features.tracking.entity.IncidentAffectedStudent;
import com.ventourkids.features.tracking.entity.TrackingAuditAction;
import com.ventourkids.features.tracking.entity.TrackingIncident;
import com.ventourkids.features.tracking.repository.IncidentAffectedStudentRepository;
import com.ventourkids.features.tracking.repository.TrackingIncidentRepository;
import com.ventourkids.features.tracking.repository.TrackingOperationAccessRepository;
import com.ventourkids.integration.kafka.KafkaEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

@Service
public class TrackingIncidentService {
    private final TrackingIncidentRepository incidentRepository;
    private final IncidentAffectedStudentRepository affectedStudentRepository;
    private final BookingRosterStudentRepository rosterStudentRepository;
    private final TrackingOperationAccessRepository accessRepository;
    private final IncidentSnapshotService snapshotService;
    private final TrackingAuditPersistenceService auditService;
    private final KafkaEventPublisher kafkaPublisher;
    private final ObjectMapper objectMapper;

    public TrackingIncidentService(
            TrackingIncidentRepository incidentRepository,
            IncidentAffectedStudentRepository affectedStudentRepository,
            BookingRosterStudentRepository rosterStudentRepository,
            TrackingOperationAccessRepository accessRepository,
            IncidentSnapshotService snapshotService,
            TrackingAuditPersistenceService auditService,
            KafkaEventPublisher kafkaPublisher,
            ObjectMapper objectMapper) {
        this.incidentRepository = incidentRepository;
        this.affectedStudentRepository = affectedStudentRepository;
        this.rosterStudentRepository = rosterStudentRepository;
        this.accessRepository = accessRepository;
        this.snapshotService = snapshotService;
        this.auditService = auditService;
        this.kafkaPublisher = kafkaPublisher;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public TrackingIncidentDto create(
            UUID operationPlanId,
            CreateTrackingIncidentRequest request,
            Authentication authentication) {
        TrackingPrincipal guide = requireRole(operationPlanId, authentication, "TOUR_GUIDE");
        TrackingIncident duplicate = incidentRepository.findByIdempotencyKey(request.idempotencyKey()).orElse(null);
        if (duplicate != null) {
            if (!operationPlanId.equals(duplicate.getOperationPlanId())) {
                throw new AppException("TRK_IDEMPOTENCY_CONFLICT",
                        "Idempotency key belongs to another operation", HttpStatus.CONFLICT);
            }
            return TrackingIncidentDto.from(duplicate, objectMapper);
        }
        Set<UUID> students = validateStudents(operationPlanId, request.affectedRosterStudentIds());
        TrackingIncident incident = new TrackingIncident();
        incident.setTourId(operationPlanId);
        incident.setOperationPlanId(operationPlanId);
        incident.setReporterId(guide.accountId());
        incident.setReporterRole(guide.role());
        incident.setIncidentType(request.incidentType().trim().toUpperCase(java.util.Locale.ROOT));
        incident.setSeverity(request.severity().trim().toUpperCase(java.util.Locale.ROOT));
        incident.setTitle(request.title().trim());
        incident.setDescription(trim(request.description()));
        incident.setIncidentTime(request.incidentTime());
        incident.setLocationText(trim(request.locationText()));
        incident.setLatitude(request.latitude());
        incident.setLongitude(request.longitude());
        incident.setLastCheckpointId(request.lastCheckpointId());
        incident.setAffectedStudentIds(json(students));
        incident.setOfflineCreated(request.offlineCreated());
        incident.setIdempotencyKey(request.idempotencyKey());
        TrackingIncident saved = incidentRepository.saveAndFlush(incident);

        students.forEach(studentId -> {
            IncidentAffectedStudent affected = new IncidentAffectedStudent();
            affected.setIncidentId(saved.getId());
            affected.setRosterStudentId(studentId);
            affectedStudentRepository.save(affected);
        });
        snapshotService.capture(saved.getId(), operationPlanId, saved.getIncidentTime());
        auditService.record(guide.accountId(), guide.role(), operationPlanId, null, saved.getId(), null,
                TrackingAuditAction.INCIDENT_CREATED, null, "ALLOWED", request.idempotencyKey());
        kafkaPublisher.publishIncidentEvent("TRACKING_INCIDENT_CREATED",
                java.util.Map.of("incidentId", saved.getId(), "operationPlanId", operationPlanId,
                        "severity", saved.getSeverity()));
        return TrackingIncidentDto.from(saved, objectMapper);
    }

    @Transactional(readOnly = true)
    public Page<TrackingIncidentDto> list(
            UUID operationPlanId,
            Pageable pageable,
            Authentication authentication) {
        requireIncidentViewer(operationPlanId, authentication);
        return incidentRepository.findByOperationPlanId(operationPlanId, pageable)
                .map(value -> TrackingIncidentDto.from(value, objectMapper));
    }

    @Transactional
    public TrackingIncidentDto acknowledge(
            UUID operationPlanId,
            UUID incidentId,
            Authentication authentication) {
        TrackingPrincipal responder = requireResponder(operationPlanId, authentication);
        TrackingIncident incident = requireIncident(operationPlanId, incidentId);
        if ("OPEN".equals(incident.getStatus())) {
            incident.setStatus("ACKNOWLEDGED");
            incident.setAcknowledgedBy(responder.accountId());
            incident.setAcknowledgedAt(Instant.now());
        }
        return TrackingIncidentDto.from(incidentRepository.save(incident), objectMapper);
    }

    @Transactional
    public TrackingIncidentDto resolve(
            UUID operationPlanId,
            UUID incidentId,
            String note,
            Authentication authentication) {
        TrackingPrincipal manager = requireRole(operationPlanId, authentication, "TOUR_MANAGER");
        TrackingIncident incident = requireIncident(operationPlanId, incidentId);
        incident.setStatus("RESOLVED");
        incident.setResolvedBy(manager.accountId());
        incident.setResolvedAt(Instant.now());
        incident.setResolutionNote(note.trim());
        return TrackingIncidentDto.from(incidentRepository.save(incident), objectMapper);
    }

    @Transactional(readOnly = true)
    public IncidentSnapshotDto snapshot(
            UUID operationPlanId,
            UUID incidentId,
            String reason,
            Authentication authentication) {
        TrackingPrincipal viewer = requireIncidentViewer(operationPlanId, authentication);
        if (reason == null || reason.isBlank()) {
            throw new AppException(TrackingErrorCodes.AUDIT_REASON_REQUIRED,
                    "Audit reason is required", HttpStatus.BAD_REQUEST);
        }
        requireIncident(operationPlanId, incidentId);
        IncidentSnapshotDto snapshot = snapshotService.read(incidentId);
        auditService.record(viewer.accountId(), viewer.role(), operationPlanId, null, incidentId, null,
                TrackingAuditAction.VIEW_INCIDENT_SNAPSHOT, reason, "ALLOWED", null);
        return snapshot;
    }

    private Set<UUID> validateStudents(UUID operationPlanId, Set<UUID> requested) {
        Set<UUID> result = requested == null ? Set.of() : new LinkedHashSet<>(requested);
        for (UUID studentId : result) {
            boolean valid = rosterStudentRepository.findById(studentId)
                    .filter(value -> operationPlanId.equals(value.getOperationPlanId()))
                    .filter(value -> value.getRosterStatus() == RosterStatus.ACTIVE)
                    .isPresent();
            if (!valid) {
                throw new AppException("TRK_ROSTER_STUDENT_NOT_FOUND",
                        "Affected student is not active in this operation", HttpStatus.BAD_REQUEST);
            }
        }
        return Set.copyOf(result);
    }

    private TrackingPrincipal requireIncidentViewer(UUID operationPlanId, Authentication authentication) {
        TrackingPrincipal principal = TrackingPrincipal.from(authentication)
                .filter(value -> value.hasRole("TOUR_GUIDE") || value.hasRole("TOUR_MANAGER")
                        || value.hasRole("SCHOOL_REPRESENTATIVE"))
                .orElseThrow(() -> denied("Incident scope denied"));
        if (!accessRepository.hasOperationAccess(principal, operationPlanId)) {
            throw denied("Account is not assigned to this operation");
        }
        return principal;
    }

    private TrackingPrincipal requireResponder(UUID operationPlanId, Authentication authentication) {
        TrackingPrincipal principal = TrackingPrincipal.from(authentication)
                .filter(value -> value.hasRole("TOUR_GUIDE") || value.hasRole("TOUR_MANAGER"))
                .orElseThrow(() -> denied("Operational responder role is required"));
        String duty = principal.hasRole("TOUR_MANAGER") ? "TOUR_MANAGER" : "TOUR_GUIDE";
        if (!accessRepository.hasActiveStaffDuty(principal.accountId(), operationPlanId, duty)) {
            throw denied("Responder is not assigned to this operation");
        }
        return principal;
    }

    private TrackingPrincipal requireRole(
            UUID operationPlanId,
            Authentication authentication,
            String role) {
        TrackingPrincipal principal = TrackingPrincipal.from(authentication)
                .filter(value -> value.hasRole(role))
                .orElseThrow(() -> denied(role + " role is required"));
        if (!accessRepository.hasActiveStaffDuty(principal.accountId(), operationPlanId, role)) {
            throw denied("Account is not assigned to this operation");
        }
        return principal;
    }

    private TrackingIncident requireIncident(UUID operationPlanId, UUID incidentId) {
        return incidentRepository.findByIdAndOperationPlanId(incidentId, operationPlanId)
                .orElseThrow(() -> new AppException("TRK_INCIDENT_NOT_FOUND",
                        "Tracking incident was not found", HttpStatus.NOT_FOUND));
    }

    private String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to serialize incident data", exception);
        }
    }

    private String trim(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private AppException denied(String message) {
        return new AppException(TrackingErrorCodes.LOCATION_SCOPE_DENIED, message, HttpStatus.FORBIDDEN);
    }
}
