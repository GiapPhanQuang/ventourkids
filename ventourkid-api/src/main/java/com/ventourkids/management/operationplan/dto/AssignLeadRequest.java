package com.ventourkids.management.operationplan.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/** TM override lead (ADR-OPPLAN-operator-self-claim §Decision 3). */
public class AssignLeadRequest {
    @NotNull
    private UUID operatorProfileId;

    private String reason;

    public UUID getOperatorProfileId() {
        return operatorProfileId;
    }

    public void setOperatorProfileId(UUID operatorProfileId) {
        this.operatorProfileId = operatorProfileId;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
