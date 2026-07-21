package com.ventourkids.management.tourcatalog.entity;

import java.time.Instant;
import java.util.UUID;

/**
 * Legacy tag entity — table dropped. Tags are now stored as text[] on tour_packages.tags.
 * Stub retained for compile compatibility.
 */
public class Tag {

    private UUID id;
    private String name;
    private String description;
    private Instant createdAt;
    private Instant updatedAt;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
