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

    @GetMapping("/{assignmentId}/trail")
    public ResponseEntity<List<TelemetryEvent>> getTrailByAssignment(@PathVariable UUID assignmentId) {
        List<TelemetryEvent> events = telemetryEventRepository.findByAssignmentIdOrderByRecordedAtAsc(assignmentId);
        return ResponseEntity.ok(events);
    }
}
