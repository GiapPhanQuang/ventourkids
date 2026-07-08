package com.ventourkids.management.activity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Request body for updating a catalog activity. Changing {@code destinationId}
 * re-validates that the new destination is ACTIVE (ADR-08). No status field —
 * lifecycle changes go through activate()/deactivate().
 */
public class UpdateActivityRequest {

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
