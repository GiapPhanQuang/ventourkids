package com.ventourkids.management.operationplan.dto;

import com.ventourkids.management.operationplan.entity.OperationPrepTaskStatus;
import jakarta.validation.constraints.NotNull;

public class UpdatePrepTaskStatusRequest {
    @NotNull
    private OperationPrepTaskStatus status;
    private String note;

    public OperationPrepTaskStatus getStatus() {
        return status;
    }

    public void setStatus(OperationPrepTaskStatus status) {
        this.status = status;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }
}
