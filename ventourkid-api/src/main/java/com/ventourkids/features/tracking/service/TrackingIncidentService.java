package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.tracking.dto.OpsDto.*;
import com.ventourkids.features.tracking.entity.IncidentReport;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.repository.TrackingIncidentReportRepository;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
        IncidentReport incident = incidentReportRepository.findById(incidentId)
                .orElseThrow(() -> new IllegalArgumentException("Incident not found: " + incidentId));

        incident.setStatus("RESOLVED");
        incident.setResolvedBy(resolverAccountId);
        incident.setResolvedAt(Instant.now());
        incident.setResolutionNote(resolutionNote);

        return incidentReportRepository.save(incident);
    }
}
