package com.ventourkids.management.incidentreview.dto;

import com.ventourkids.features.incident.entity.IncidentSeverity;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Request body for escalating an incident severity (UC-INC-04, BR-101, BR-102).
 */
public class EscalateIncidentRequest {

    @NotNull
    private IncidentSeverity newSeverity;

    @NotBlank
    @Size(max = 1000)
    private String reason;

    public IncidentSeverity getNewSeverity() { return newSeverity; }
    public void setNewSeverity(IncidentSeverity newSeverity) { this.newSeverity = newSeverity; }

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
}
