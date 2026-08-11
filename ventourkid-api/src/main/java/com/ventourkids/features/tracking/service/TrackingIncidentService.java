package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.incident.event.IncidentResolvedEvent;
import com.ventourkids.features.tracking.dto.OpsDto.*;
import com.ventourkids.features.tracking.entity.IncidentReport;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.repository.TrackingIncidentReportRepository;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class TrackingIncidentService {

    private final TrackingIncidentReportRepository incidentReportRepository;
    private final TrackerAssignmentRepository trackerAssignmentRepository;
    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public IncidentReport createIncident(CreateIncidentRequest request, UUID reporterAccountId) {
        if (request.getIdempotencyKey() != null && !request.getIdempotencyKey().isEmpty()) {
            var existing = incidentReportRepository.findByIdempotencyKey(request.getIdempotencyKey());
            if (existing.isPresent()) return existing.get();
        }

        List<Object> snapshotObjects = new ArrayList<>();
        if (request.getOperationPlanId() != null) {
            List<TrackerAssignment> assignments = trackerAssignmentRepository.findByOperationPlanIdAndActiveTrue(request.getOperationPlanId());
            for (TrackerAssignment a : assignments) {
                if (a.getLastLocation() != null) {
                    try {
                        snapshotObjects.add(objectMapper.readValue(a.getLastLocation(), Object.class));
                    } catch (Exception ignored) {
                        snapshotObjects.add(Map.of("raw", a.getLastLocation()));
                    }
                }
            }
        }

        String snapshotsJson = "[]";
        try {
            snapshotsJson = objectMapper.writeValueAsString(snapshotObjects);
        } catch (Exception e) {
            log.error("Failed to serialize tracking snapshots for incident", e);
        }

        String affectedIdsStr = "[]";
        if (request.getAffectedRosterStudentIds() != null) {
            try {
                affectedIdsStr = objectMapper.writeValueAsString(request.getAffectedRosterStudentIds());
            } catch (Exception e) {
                affectedIdsStr = request.getAffectedRosterStudentIds().stream()
                        .map(UUID::toString)
                        .collect(Collectors.joining(",", "[", "]"));
            }
        }

        IncidentReport incident = IncidentReport.builder()
                .tourId(request.getTourId())
                .tourInstanceId(request.getTourInstanceId())
                .operationPlanId(request.getOperationPlanId())
                .reporterId(reporterAccountId)
                .reporterRole(request.getReporterRole() != null ? request.getReporterRole() : "STAFF")
                .incidentType(request.getIncidentType())
                .severity(request.getSeverity())
                .status("OPEN")
                .title(request.getTitle())
                .description(request.getDescription())
                .incidentTime(request.getIncidentTime() != null ? request.getIncidentTime() : Instant.now())
                .locationText(request.getLocationText())
                .latitude(request.getLatitude())
                .longitude(request.getLongitude())
                .affectedStudentIds(affectedIdsStr)
                .idempotencyKey(request.getIdempotencyKey())
                .isOfflineCreated(Boolean.TRUE.equals(request.getOfflineCreated()))
                .trackingSnapshots(snapshotsJson)
                .evidences("[]")
                .build();

        return incidentReportRepository.save(incident);
    }

    public List<IncidentReport> getIncidentsByPlan(UUID operationPlanId) {
        return incidentReportRepository.findByOperationPlanId(operationPlanId);
    }

    @Transactional
    public IncidentReport resolveIncident(UUID incidentId, String resolutionNote, UUID resolverAccountId) {
        if (!StringUtils.hasText(resolutionNote) || resolutionNote.trim().length() < 10
                || resolutionNote.trim().length() > 3000) {
            throw new AppException("INC_NOTE_REQUIRED",
                    "Resolution note must be between 10 and 3000 characters", HttpStatus.BAD_REQUEST);
        }
        IncidentReport incident = incidentReportRepository.findById(incidentId)
                .orElseThrow(() -> new AppException("INC_NOT_FOUND", "Incident not found", HttpStatus.NOT_FOUND));

        if ("CLOSED".equalsIgnoreCase(incident.getStatus())) {
            throw new AppException("INC_ALREADY_CLOSED",
                    "Cannot resolve a closed incident", HttpStatus.CONFLICT);
        }
        if ("RESOLVED".equalsIgnoreCase(incident.getStatus())) {
            throw new AppException("INC_ALREADY_RESOLVED",
                    "Incident is already resolved", HttpStatus.CONFLICT);
        }

        String note = resolutionNote.trim();
        incident.setStatus("RESOLVED");
        incident.setResolvedBy(resolverAccountId);
        incident.setResolvedAt(Instant.now());
        incident.setResolutionNote(note);
        IncidentReport saved = incidentReportRepository.save(incident);

        eventPublisher.publishEvent(new IncidentResolvedEvent(
                saved.getId(), saved.getTourId(), resolverAccountId, note, Instant.now()));

        return saved;
    }
}
