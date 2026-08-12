package com.ventourkids.management.incidentreview.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request body for resolving an incident (UC-INC-05, BR-105).
 */
public class ResolveIncidentRequest {

    @NotBlank
    @Size(min = 10, max = 3000)
    private String resolutionNote;

    public String getResolutionNote() { return resolutionNote; }
    public void setResolutionNote(String resolutionNote) { this.resolutionNote = resolutionNote; }
}
