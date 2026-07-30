package com.ventourkids.management.operationplan.dto;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public class CreatePlanItemRequest {
    private String itemKind;
    private UUID anchorCheckpointId;
    private UUID activityId;
    private UUID operationVehicleId;
    private Boolean required;
    private String title;
    private Instant plannedStart;
    private Instant plannedEnd;
    private Map<String, Object> config;

    public String getItemKind() {
        return itemKind;
    }

    public void setItemKind(String itemKind) {
        this.itemKind = itemKind;
    }

    public UUID getAnchorCheckpointId() {
        return anchorCheckpointId;
    }

    public void setAnchorCheckpointId(UUID anchorCheckpointId) {
        this.anchorCheckpointId = anchorCheckpointId;
    }

    public UUID getActivityId() {
        return activityId;
    }

    public void setActivityId(UUID activityId) {
        this.activityId = activityId;
    }

    public UUID getOperationVehicleId() {
        return operationVehicleId;
    }

    public void setOperationVehicleId(UUID operationVehicleId) {
        this.operationVehicleId = operationVehicleId;
    }

    public Boolean getRequired() {
        return required;
    }

    public void setRequired(Boolean required) {
        this.required = required;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public Instant getPlannedStart() {
        return plannedStart;
    }

    public void setPlannedStart(Instant plannedStart) {
        this.plannedStart = plannedStart;
    }

    public Instant getPlannedEnd() {
        return plannedEnd;
    }

    public void setPlannedEnd(Instant plannedEnd) {
        this.plannedEnd = plannedEnd;
    }

    public Map<String, Object> getConfig() {
        return config;
    }

    public void setConfig(Map<String, Object> config) {
        this.config = config;
    }
}
