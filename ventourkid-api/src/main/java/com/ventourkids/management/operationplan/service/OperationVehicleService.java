package com.ventourkids.management.operationplan.service;

import com.ventourkids.management.operationplan.dto.AssignAccompanyingVehicleRequest;
import com.ventourkids.management.operationplan.dto.AssignStudentVehicleRequest;
import com.ventourkids.management.operationplan.dto.AssignVehicleGuideRequest;
import com.ventourkids.management.operationplan.dto.CreateOperationVehicleRequest;
import com.ventourkids.management.operationplan.dto.LinkVehicleRequest;
import com.ventourkids.management.operationplan.dto.OperationVehicleResponse;
import com.ventourkids.management.operationplan.dto.PlaceVehicleGuideRequest;
import com.ventourkids.management.operationplan.dto.UpdateOperationVehicleRequest;

import java.util.List;
import java.util.UUID;

/**
 * CRUD dòng xe trong plan + gán xe thật/HDV + xếp học sinh (EDS-002 §2/§7).
 * Vị trí realtime lấy từ GPS điện thoại HDV được gán trên xe ({@code tour_guide_profile_id}).
 */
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

    /** Check registry R1 ACTIVE (TDD OPPLAN-TC-132) — lỗi TGD_GUIDE_NOT_ACTIVE nếu không. Prefer placement API. */
    OperationVehicleResponse assignGuide(UUID planId, UUID vehicleRowId, AssignVehicleGuideRequest req,
            UUID actorAccountId, boolean actorIsManagerOrAdmin);

    /**
     * Atomic place: ensure accompanying TOUR_GUIDE on plan + set vehicle + sync primary.
     * Body must include accompanyingId or registryGuideId.
     */
    OperationVehicleResponse placeGuide(UUID planId, UUID vehicleRowId, PlaceVehicleGuideRequest req,
            UUID actorAccountId, boolean actorIsManagerOrAdmin);

    /** Clear accompanying TOUR_GUIDE on this vehicle and primary guide slot. */
    OperationVehicleResponse clearGuidePlacement(UUID planId, UUID vehicleRowId,
            UUID actorAccountId, boolean actorIsManagerOrAdmin);

    /** Xếp/gỡ 1 học sinh vào xe (F2, TDD OPPLAN-TC-131) — ghi lịch sử qua operation_vehicle_rosters. */
    void assignStudent(UUID planId, UUID rosterStudentId, AssignStudentVehicleRequest req, UUID actorAccountId,
            boolean actorIsManagerOrAdmin);

    /**
     * Xếp/gỡ 1 người lớn đi kèm (GV/PH/HDV/y tế import từ accompanying) vào xe — set thẳng
     * {@code booking_roster_accompanying.operation_vehicle_id}.
     */
    void assignAccompanying(UUID planId, UUID accompanyingId, AssignAccompanyingVehicleRequest req,
            UUID actorAccountId, boolean actorIsManagerOrAdmin);

}
