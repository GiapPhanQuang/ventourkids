package com.ventourkids.management.transportsupplier.service;

import com.ventourkids.management.transportsupplier.dto.CreateTransportProviderRequest;
import com.ventourkids.management.transportsupplier.dto.TransportProviderResponse;
import com.ventourkids.management.transportsupplier.dto.UpdateTransportProviderRequest;
import com.ventourkids.management.transportsupplier.entity.TransportProviderStatus;

import java.util.List;
import java.util.UUID;

public interface TransportProviderService {
    TransportProviderResponse create(CreateTransportProviderRequest req, UUID actorAccountId);

    TransportProviderResponse update(UUID id, UpdateTransportProviderRequest req, UUID actorAccountId);

    TransportProviderResponse findById(UUID id);

    List<TransportProviderResponse> findAll(TransportProviderStatus statusFilter, String keyword);

    TransportProviderResponse activate(UUID id, UUID actorAccountId);

    TransportProviderResponse deactivate(UUID id, UUID actorAccountId);
}
