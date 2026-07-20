package com.ventourkids.management.operationplan.service;

import com.ventourkids.management.operationplan.dto.AssignGroupGuideRequest;
import com.ventourkids.management.operationplan.dto.AssignGroupTrackerRequest;
import com.ventourkids.management.operationplan.dto.AssignGroupVehicleRequest;
import com.ventourkids.management.operationplan.dto.AssignStudentGroupRequest;
import com.ventourkids.management.operationplan.dto.CreateOperationGroupRequest;
import com.ventourkids.management.operationplan.dto.OperationGroupResponse;
import com.ventourkids.management.operationplan.dto.UpdateOperationGroupRequest;

import java.util.List;
import java.util.UUID;

/**
 * CRUD nhóm hiện trường + gán xe/HDV/tracker/học sinh (EDS-002 §2/§7). Mọi mutation nhận
 * {@code actorIsManagerOrAdmin} để chặn sửa sau READY trừ TM/Admin authorize (BR-36,
 * OPPLAN_LOCKED_CHANGE_FORBIDDEN nếu vi phạm).
 */
public interface OperationGroupService {
    List<OperationGroupResponse> findByPlan(UUID planId);

    OperationGroupResponse create(UUID planId, CreateOperationGroupRequest req, UUID actorAccountId,
            boolean actorIsManagerOrAdmin);

    OperationGroupResponse update(UUID planId, UUID groupId, UpdateOperationGroupRequest req, UUID actorAccountId,
            boolean actorIsManagerOrAdmin);

    void delete(UUID planId, UUID groupId, UUID actorAccountId, boolean actorIsManagerOrAdmin);

    OperationGroupResponse assignVehicle(UUID planId, UUID groupId, AssignGroupVehicleRequest req,
            UUID actorAccountId, boolean actorIsManagerOrAdmin);

    /** Check registry R1 ACTIVE (TDD OPPLAN-TC-132) — lỗi TGD_GUIDE_NOT_ACTIVE nếu không. */
    OperationGroupResponse assignGuide(UUID planId, UUID groupId, AssignGroupGuideRequest req, UUID actorAccountId,
            boolean actorIsManagerOrAdmin);

    /** Check registry R3 AVAILABLE. */
    OperationGroupResponse assignTracker(UUID planId, UUID groupId, AssignGroupTrackerRequest req,
            UUID actorAccountId, boolean actorIsManagerOrAdmin);

    /** Xếp/gỡ 1 học sinh vào nhóm (F2, TDD OPPLAN-TC-131). */
    void assignStudent(UUID planId, UUID rosterStudentId, AssignStudentGroupRequest req, UUID actorAccountId,
            boolean actorIsManagerOrAdmin);
}
