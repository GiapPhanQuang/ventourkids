package com.ventourkids.management.operationplan.dto;

import java.util.UUID;

/** operationVehicleId=null → gỡ người lớn đi kèm khỏi xe hiện tại. */
public class AssignAccompanyingVehicleRequest {
    private UUID operationVehicleId;

    public UUID getOperationVehicleId() {
        return operationVehicleId;
    }

    public void setOperationVehicleId(UUID operationVehicleId) {
        this.operationVehicleId = operationVehicleId;
    }
}
