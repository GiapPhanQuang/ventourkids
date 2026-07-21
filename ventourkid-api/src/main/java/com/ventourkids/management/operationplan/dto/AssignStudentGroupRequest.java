package com.ventourkids.management.operationplan.dto;

import java.util.UUID;

/** operationGroupId=null → gỡ em khỏi nhóm hiện tại (về trạng thái "chưa xếp nhóm"). */
public class AssignStudentGroupRequest {
    private UUID operationGroupId;

    public UUID getOperationGroupId() {
        return operationGroupId;
    }

    public void setOperationGroupId(UUID operationGroupId) {
        this.operationGroupId = operationGroupId;
    }
}
