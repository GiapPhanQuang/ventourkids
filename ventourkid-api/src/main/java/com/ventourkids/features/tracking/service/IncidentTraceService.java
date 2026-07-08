package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.dto.IncidentTraceDto;
import com.ventourkids.features.tracking.dto.LastKnownLocationDto;
import com.ventourkids.features.tracking.dto.TrackerLocationDto;
import com.ventourkids.features.tracking.dto.TrailPointDto;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class IncidentTraceService {
    private final LastKnownLocationService lastKnownLocationService;
    private final TrackingTrailService trackingTrailService;
    private final LocationSnapshotService locationSnapshotService;

    public IncidentTraceService(LastKnownLocationService lastKnownLocationService,
                                TrackingTrailService trackingTrailService,
                                LocationSnapshotService locationSnapshotService) {
        this.lastKnownLocationService = lastKnownLocationService;
        this.trackingTrailService = trackingTrailService;
        this.locationSnapshotService = locationSnapshotService;
    }

    public IncidentTraceDto getIncidentTrace(UUID studentId, UUID operationPlanId, Instant from, Instant to) {
        Optional<LastKnownLocationDto> studentLocOpt = lastKnownLocationService.getLastKnownLocation(studentId, operationPlanId);

        if (studentLocOpt.isPresent()) {
            LastKnownLocationDto studentLoc = studentLocOpt.get();
            List<TrailPointDto> trail = trackingTrailService.getTrail(studentLoc.assignmentId(), from, to);
            return new IncidentTraceDto(studentLoc, null, trail, "CHECKPOINT_OK", "HEADCOUNT_MATCHED");
        } else {
            List<TrackerLocationDto> vehicleLocs = locationSnapshotService.locationsForOperationPlan(operationPlanId, "ADMIN");
            TrackerLocationDto vehicleLoc = vehicleLocs.isEmpty() ? null : vehicleLocs.get(0);
            return new IncidentTraceDto(null, vehicleLoc, Collections.emptyList(), "CHECKPOINT_PENDING_CONTEXT", "HEADCOUNT_CONTEXT_PLACEHOLDER");
        }
    }
}
