package com.ventourkids.management.destination.service;

import com.ventourkids.management.destination.dto.CreateDestinationRequest;
import com.ventourkids.management.destination.dto.DestinationResponse;
import com.ventourkids.management.destination.dto.UpdateDestinationRequest;
import com.ventourkids.management.destination.entity.DestinationStatus;
import com.ventourkids.management.destination.service.DestinationDedupeService.DestinationCandidate;
import com.ventourkids.management.destination.service.DestinationDedupeService.DestinationDuplicateMatch;

import java.util.List;
import java.util.UUID;

/**
 * Destination partner catalog operations (KTBMS-DESTINATION-EDS-001 §8.1).
 * No delete — lifecycle is activate()/deactivate() only (soft state, ADR-06).
 */
public interface DestinationService {

    DestinationResponse create(CreateDestinationRequest req, UUID actorAccountId);

    DestinationResponse update(UUID id, UpdateDestinationRequest req, UUID actorAccountId);

    DestinationResponse findById(UUID id);

    List<DestinationResponse> findAll(DestinationStatus statusFilter, String keyword);

    /** @throws com.ventourkids.common.exception.AppException DST_ALREADY_ACTIVE (409) if already ACTIVE */
    DestinationResponse activate(UUID id, UUID actorAccountId);

    /** @throws com.ventourkids.common.exception.AppException DST_ALREADY_INACTIVE (409) if already INACTIVE */
    DestinationResponse deactivate(UUID id, UUID actorAccountId);

    List<DestinationDuplicateMatch> checkDuplicates(DestinationCandidate candidate, UUID excludeDestinationId);
}
