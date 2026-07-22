package com.ventourkids.management.operationplan.dto;

import java.util.UUID;

/** operationVehicleId=null → gỡ em khỏi xe hiện tại (về trạng thái "đã vào chuyến, chưa xếp xe"). */
public class AssignStudentVehicleRequest {
    private UUID operationVehicleId;

    public UUID getOperationVehicleId() {
        return operationVehicleId;
    }

    public void setOperationVehicleId(UUID operationVehicleId) {
        this.operationVehicleId = operationVehicleId;
    }
}
