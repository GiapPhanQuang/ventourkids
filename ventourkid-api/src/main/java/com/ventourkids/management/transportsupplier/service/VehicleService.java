package com.ventourkids.management.transportsupplier.service;

import com.ventourkids.management.transportsupplier.dto.CreateVehicleRequest;
import com.ventourkids.management.transportsupplier.dto.UpdateVehicleRequest;
import com.ventourkids.management.transportsupplier.dto.VehicleResponse;
import com.ventourkids.management.transportsupplier.entity.VehicleStatus;

import java.util.List;
import java.util.UUID;

public interface VehicleService {
    VehicleResponse create(CreateVehicleRequest req, UUID actorAccountId);

    VehicleResponse update(UUID id, UpdateVehicleRequest req, UUID actorAccountId);

    VehicleResponse findById(UUID id);

    List<VehicleResponse> findAll(VehicleStatus statusFilter, UUID providerId, UUID vehicleTypeId, String keyword);

    VehicleResponse activate(UUID id, UUID actorAccountId);

    VehicleResponse deactivate(UUID id, UUID actorAccountId);
}
