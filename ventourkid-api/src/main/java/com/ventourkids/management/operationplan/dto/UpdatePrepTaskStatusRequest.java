package com.ventourkids.management.operationplan.dto;

import com.ventourkids.management.operationplan.entity.OperationPrepTaskStatus;
import jakarta.validation.constraints.NotNull;

public class UpdatePrepTaskStatusRequest {
    @NotNull
    private OperationPrepTaskStatus status;

    public OperationPrepTaskStatus getStatus() {
        return status;
    }

    public void setStatus(OperationPrepTaskStatus status) {
        this.status = status;
    }
}
