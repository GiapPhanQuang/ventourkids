package com.ventourkids.features.aiassistant.entity;

import java.time.Instant;
import java.util.UUID;

/**
 * AI knowledge document — table {@code ai_knowledge_document} dropped.
 * Documents are now chunks stored in {@link AiKnowledgeChunk}. Stub retained
 * for compile and service compatibility.
 */
public class AiKnowledgeDocument {

    private UUID id = UUID.randomUUID();
    private String originalFileName;
    private String storagePath;
    private boolean active = true;
    private UUID uploadedBy;
    private Instant createdAt = Instant.now();
    private Instant updatedAt = Instant.now();

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public String getOriginalFileName() { return originalFileName; }
    public void setOriginalFileName(String originalFileName) { this.originalFileName = originalFileName; }

    public String getStoragePath() { return storagePath; }
    public void setStoragePath(String storagePath) { this.storagePath = storagePath; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    public UUID getUploadedBy() { return uploadedBy; }
    public void setUploadedBy(UUID uploadedBy) { this.uploadedBy = uploadedBy; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
