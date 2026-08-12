package com.ventourkids.management.operationplan.dto;

/** Force-start thủ công READY→IN_PROGRESS (businessflow.md §8.2, Q21) — dự phòng ngoài auto-trigger. */
public class StartPlanRequest {
    private String reason;
    private boolean overrideRequiredItems;

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public boolean isOverrideRequiredItems() {
        return overrideRequiredItems;
    }

    public void setOverrideRequiredItems(boolean overrideRequiredItems) {
        this.overrideRequiredItems = overrideRequiredItems;
    }
}
