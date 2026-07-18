package com.ventourkids.management.blog.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "blog_media_assets")
public class BlogMediaAsset {
    @Id
    private UUID id;

    @Column(name = "document_metadata_id", nullable = false, unique = true)
    private UUID documentMetadataId;

    @Column(name = "uploaded_by", nullable = false)
    private UUID uploadedBy;

    @Enumerated(EnumType.STRING)
    @Column(name = "media_type", nullable = false, length = 20)
    private BlogMediaType mediaType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BlogMediaUsage usage;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    void prePersist() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        createdAt = Instant.now();
    }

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
}
