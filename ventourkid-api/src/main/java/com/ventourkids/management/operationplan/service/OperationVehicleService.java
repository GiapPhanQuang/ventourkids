package com.ventourkids.management.operationplan.service;

import com.ventourkids.management.operationplan.dto.CreateOperationVehicleRequest;
import com.ventourkids.management.operationplan.dto.LinkVehicleRequest;
import com.ventourkids.management.operationplan.dto.OperationVehicleResponse;
import com.ventourkids.management.operationplan.dto.UpdateOperationVehicleRequest;

import java.util.List;
import java.util.UUID;

/** CRUD dòng xe trong plan + gán xe thật từ registry (EDS-002 §2/§7). */
public interface OperationVehicleService {
    List<OperationVehicleResponse> findByPlan(UUID planId);

    OperationVehicleResponse create(UUID planId, CreateOperationVehicleRequest req, UUID actorAccountId,
            boolean actorIsManagerOrAdmin);

    OperationVehicleResponse update(UUID planId, UUID vehicleRowId, UpdateOperationVehicleRequest req,
            UUID actorAccountId, boolean actorIsManagerOrAdmin);

    void delete(UUID planId, UUID vehicleRowId, UUID actorAccountId, boolean actorIsManagerOrAdmin);

    /** Check registry R2 ACTIVE — auto điền plateNumber/seatCapacity từ Vehicle thật. */
    OperationVehicleResponse link(UUID planId, UUID vehicleRowId, LinkVehicleRequest req, UUID actorAccountId,
            boolean actorIsManagerOrAdmin);
}
