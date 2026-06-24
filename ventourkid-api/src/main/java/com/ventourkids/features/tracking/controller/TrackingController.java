package com.ventourkids.features.tracking.controller;

import com.ventourkids.features.tracking.dto.TelemetryPayload;
import com.ventourkids.features.tracking.entity.LocationHistory;
import com.ventourkids.features.tracking.service.TrackingService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/tracking")
@RequiredArgsConstructor
public class TrackingController {

    private final TrackingService trackingService;

    @PostMapping("/location")
    public ResponseEntity<Void> ingestLocation(@RequestBody TelemetryPayload payload) {
        trackingService.ingestTelemetry(payload);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/tours/{tourId}/vehicle")
    public ResponseEntity<List<LocationHistory>> getVehicleLocation(@PathVariable String tourId) {
        return ResponseEntity.ok(trackingService.getGroupVehicleLocation(tourId));
    }

    @GetMapping("/target/{targetId}")
    public ResponseEntity<LocationHistory> getSelectedTrackerLocation(@PathVariable String targetId) {
        return ResponseEntity.ok(trackingService.getSelectedTrackerLocation(targetId));
    }
    
    @GetMapping("/raw/{trackerId}")
    public ResponseEntity<LocationHistory> getRawLocation(@PathVariable String trackerId) {
        return ResponseEntity.ok(trackingService.getRawLocation(trackerId));
    }
}
