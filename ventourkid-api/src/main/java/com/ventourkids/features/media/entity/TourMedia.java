package com.ventourkids.features.media.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "tour_media")
public class TourMedia {
    @Id
    private UUID id;

    @Column(name = "tour_id", nullable = false)
    private UUID tourId;

    @Column(name = "activity_id")
    private UUID activityId;

    @Column(name = "checkpoint_id")
    private UUID checkpointId;

    @Column(name = "group_id")
    private UUID groupId;

    @Column(name = "uploader_account_id", nullable = false)
    private UUID uploaderAccountId;

    @Column(name = "uploader_role", nullable = false, length = 64)
    private String uploaderRole;

    @Column(name = "document_metadata_id", nullable = false)
    private UUID documentMetadataId;

    /**
     * When set, this media is retained under INCIDENT policy and excluded from MEDIA retention purge.
     */
    @Column(name = "incident_id")
    private UUID incidentId;

    @Enumerated(EnumType.STRING)
    @Column(name = "media_type", nullable = false, length = 16)
    private MediaType mediaType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private MediaStatus status = MediaStatus.PENDING_REVIEW;

    @Column(length = 500)
    private String caption;

    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;

    @Enumerated(EnumType.STRING)
    @Column(name = "face_processing_status", nullable = false, length = 32)
    private FaceProcessingStatus faceProcessingStatus = FaceProcessingStatus.NOT_REQUIRED;

    @Column(name = "face_processing_error", length = 500)
    private String faceProcessingError;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> interactions = new LinkedHashMap<>();

    @Column(name = "reviewed_by_account_id")
    private UUID reviewedByAccountId;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "captured_at")
    private Instant capturedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (interactions == null) {
            interactions = new LinkedHashMap<>();
        }
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getTourId() {
        return tourId;
    }

    public void setTourId(UUID tourId) {
        this.tourId = tourId;
    }

    public UUID getActivityId() {
        return activityId;
    }

    public void setActivityId(UUID activityId) {
        this.activityId = activityId;
    }

    public UUID getCheckpointId() {
        return checkpointId;
    }

    public void setCheckpointId(UUID checkpointId) {
        this.checkpointId = checkpointId;
    }

    public UUID getGroupId() {
        return groupId;
    }

    public void setGroupId(UUID groupId) {
        this.groupId = groupId;
    }

    public UUID getUploaderAccountId() {
        return uploaderAccountId;
    }

    public void setUploaderAccountId(UUID uploaderAccountId) {
        this.uploaderAccountId = uploaderAccountId;
    }

    public String getUploaderRole() {
        return uploaderRole;
    }

    public void setUploaderRole(String uploaderRole) {
        this.uploaderRole = uploaderRole;
    }

    public UUID getDocumentMetadataId() {
        return documentMetadataId;
    }

    public void setDocumentMetadataId(UUID documentMetadataId) {
        this.documentMetadataId = documentMetadataId;
    }

    public UUID getIncidentId() {
        return incidentId;
    }

    public void setIncidentId(UUID incidentId) {
        this.incidentId = incidentId;
    }

    public MediaType getMediaType() {
        return mediaType;
    }

    public void setMediaType(MediaType mediaType) {
        this.mediaType = mediaType;
    }

    public MediaStatus getStatus() {
        return status;
    }

    public void setStatus(MediaStatus status) {
        this.status = status;
    }

    public String getCaption() {
        return caption;
    }

    public void setCaption(String caption) {
        this.caption = caption;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }

    public void setRejectionReason(String rejectionReason) {
        this.rejectionReason = rejectionReason;
    }

    public FaceProcessingStatus getFaceProcessingStatus() {
        return faceProcessingStatus;
    }

    public void setFaceProcessingStatus(FaceProcessingStatus faceProcessingStatus) {
        this.faceProcessingStatus = faceProcessingStatus;
    }

    public String getFaceProcessingError() {
        return faceProcessingError;
    }

    public void setFaceProcessingError(String faceProcessingError) {
        this.faceProcessingError = faceProcessingError;
    }

    public Map<String, Object> getInteractions() {
        return interactions;
    }

    public void setInteractions(Map<String, Object> interactions) {
        this.interactions = interactions == null ? new LinkedHashMap<>() : interactions;
    }

    public UUID getReviewedByAccountId() {
        return reviewedByAccountId;
    }

    public void setReviewedByAccountId(UUID reviewedByAccountId) {
        this.reviewedByAccountId = reviewedByAccountId;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }

    public void setReviewedAt(Instant reviewedAt) {
        this.reviewedAt = reviewedAt;
    }

    public Instant getCapturedAt() {
        return capturedAt;
    }

    public void setCapturedAt(Instant capturedAt) {
        this.capturedAt = capturedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

}
