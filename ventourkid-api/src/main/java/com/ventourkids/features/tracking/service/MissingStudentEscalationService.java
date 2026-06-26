package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.dto.TrackerLocationDto;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

@Service
public class MissingStudentEscalationService {
    private final LocationSnapshotService locationSnapshotService;

    public MissingStudentEscalationService(LocationSnapshotService locationSnapshotService) {
        this.locationSnapshotService = locationSnapshotService;
    }

    public Optional<TrackerLocationDto> latestKnownTrackerLocation(UUID assignmentId) {
        return locationSnapshotService.locationForAssignment(assignmentId, "TOUR_MANAGER");
    }
}
