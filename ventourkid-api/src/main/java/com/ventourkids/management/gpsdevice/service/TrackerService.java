package com.ventourkids.management.gpsdevice.service;

import com.ventourkids.management.gpsdevice.dto.ChangeTrackerStatusRequest;
import com.ventourkids.management.gpsdevice.dto.RegisterTrackerRequest;
import com.ventourkids.management.gpsdevice.dto.TrackerResponse;
import com.ventourkids.management.gpsdevice.entity.TrackerStatus;

import java.util.List;
import java.util.UUID;

public interface TrackerService {
    TrackerResponse register(RegisterTrackerRequest req, UUID actorAccountId);

    TrackerResponse findById(UUID id);

    TrackerResponse findByDeviceCode(String deviceCode);

    List<TrackerResponse> findAll(TrackerStatus statusFilter, String keyword);

    TrackerResponse changeStatus(UUID id, ChangeTrackerStatusRequest req, UUID actorAccountId);
}
