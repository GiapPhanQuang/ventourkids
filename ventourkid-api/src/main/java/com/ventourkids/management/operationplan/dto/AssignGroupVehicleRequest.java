package com.ventourkids.management.operationplan.dto;

import java.util.UUID;

/** operationVehicleId=null → bỏ gán xe khỏi nhóm. */
public class AssignGroupVehicleRequest {
    private UUID operationVehicleId;

    public UUID getOperationVehicleId() {
        return operationVehicleId;
    }

    public void setOperationVehicleId(UUID operationVehicleId) {
        this.operationVehicleId = operationVehicleId;
    }
}
