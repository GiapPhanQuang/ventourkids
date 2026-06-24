package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.dto.TelemetryPayload;
import com.ventourkids.features.tracking.entity.LocationHistory;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
public class TrackingService {

    public void ingestTelemetry(TelemetryPayload payload) {
        // Minimum implementation to pass tests
    }

    public List<LocationHistory> getGroupVehicleLocation(String tourId) {
        return List.of();
    }

    public LocationHistory getSelectedTrackerLocation(String targetId) {
        return new LocationHistory();
    }

    public LocationHistory getRawLocation(String trackerId) {
        return new LocationHistory();
    }
}
