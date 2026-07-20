package com.ventourkids.management.blog.entity;

import java.time.Instant;
import java.util.UUID;

/**
 * Legacy blog media asset entity — table dropped. Blog media assets now stored as JSONB on
 * {@code blog_posts.media}. Stub retained for compile compatibility.
 */
public class BlogMediaAsset {

    private UUID id;
    private UUID documentMetadataId;
    private UUID uploadedBy;
    private BlogMediaType mediaType;
    private BlogMediaUsage usage;
    private Instant createdAt;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getDocumentMetadataId() { return documentMetadataId; }
    public void setDocumentMetadataId(UUID documentMetadataId) { this.documentMetadataId = documentMetadataId; }
    public UUID getUploadedBy() { return uploadedBy; }
    public void setUploadedBy(UUID uploadedBy) { this.uploadedBy = uploadedBy; }
    public BlogMediaType getMediaType() { return mediaType; }
    public void setMediaType(BlogMediaType mediaType) { this.mediaType = mediaType; }
    public BlogMediaUsage getUsage() { return usage; }
    public void setUsage(BlogMediaUsage usage) { this.usage = usage; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
