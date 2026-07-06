package com.ventourkids.management.activity.service;

import com.ventourkids.management.activity.dto.ActivityResponse;
import com.ventourkids.management.activity.dto.CreateActivityRequest;
import com.ventourkids.management.activity.dto.UpdateActivityRequest;
import com.ventourkids.management.activity.entity.ActivityStatus;

import java.util.List;
import java.util.UUID;

/**
 * Catalog activity operations (KTBMS-ACTIVITY-EDS-001 §8.1). create/update
 * validate that the referenced destination exists and is ACTIVE
 * (ACT_DESTINATION_NOT_FOUND / ACT_DESTINATION_NOT_ACTIVE — ADR-08). No delete.
 */
public interface ActivityService {

    ActivityResponse create(CreateActivityRequest req, UUID actorAccountId);

    ActivityResponse update(UUID id, UpdateActivityRequest req, UUID actorAccountId);

    ActivityResponse findById(UUID id);

    List<ActivityResponse> findAll(ActivityStatus statusFilter, UUID destinationId, String keyword);

    ActivityResponse activate(UUID id, UUID actorAccountId);

    ActivityResponse deactivate(UUID id, UUID actorAccountId);
}
