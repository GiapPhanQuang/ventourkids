package com.ventourkids.management.activity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Request body for creating a catalog activity (KTBMS-ACTIVITY-EDS-001 §8.2).
 */
public class CreateActivityRequest {

    @NotBlank
    @Size(max = 200)
    private String name;

    private String detail;

    @NotNull
    private UUID destinationId;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDetail() {
        return detail;
    }

    public void setDetail(String detail) {
        this.detail = detail;
    }

    public UUID getDestinationId() {
        return destinationId;
    }

    public void setDestinationId(UUID destinationId) {
        this.destinationId = destinationId;
    }
}
