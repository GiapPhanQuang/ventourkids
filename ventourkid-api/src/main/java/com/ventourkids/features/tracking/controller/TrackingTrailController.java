package com.ventourkids.features.tracking.controller;

import com.ventourkids.features.tracking.entity.TelemetryEvent;
import com.ventourkids.features.tracking.repository.TelemetryEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tracking/assignments")
@RequiredArgsConstructor
public class TrackingTrailController {

    private final TelemetryEventRepository telemetryEventRepository;

    // LEGACY (SRS audit 2026-08-15): removed from use case list as UC-113 "View Tracking Trail
    // Snapshot" — no web or mobile caller found anywhere in the codebase. Note this is a
    // different endpoint from the personal-tracker trail used during missing-student incident
    // handling (see MissingStudentContextResolver), which is live and wired to UC-65.
    @GetMapping("/{assignmentId}/trail")
    public ResponseEntity<List<TelemetryEvent>> getTrailByAssignment(@PathVariable UUID assignmentId) {
        List<TelemetryEvent> events = telemetryEventRepository.findByAssignmentIdOrderByRecordedAtAsc(assignmentId);
        return ResponseEntity.ok(events);
    }
}
