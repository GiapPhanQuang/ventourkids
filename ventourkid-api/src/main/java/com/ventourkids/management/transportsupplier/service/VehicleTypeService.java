package com.ventourkids.management.transportsupplier.service;

import com.ventourkids.management.transportsupplier.dto.CreateVehicleTypeRequest;
import com.ventourkids.management.transportsupplier.dto.UpdateVehicleTypeRequest;
import com.ventourkids.management.transportsupplier.dto.VehicleTypeResponse;

import java.util.List;
import java.util.UUID;

public interface VehicleTypeService {
    VehicleTypeResponse create(CreateVehicleTypeRequest req, UUID actorAccountId);

    VehicleTypeResponse update(UUID id, UpdateVehicleTypeRequest req, UUID actorAccountId);

    VehicleTypeResponse findById(UUID id);

    List<VehicleTypeResponse> findAll(String keyword);
}
