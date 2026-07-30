package com.ventourkids.features.media.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Physical storage for the logical media_student_match step.
 */
@Entity
@Table(name = "media_face_matches")
public class MediaFaceMatch {

    @Id
    private UUID id;

    @Column(name = "media_id", nullable = false)
    private UUID mediaId;

    @Column(name = "student_id")
    private UUID studentId;

    @Column(name = "student_display_name")
    private String studentDisplayName;

    @Column
    private BigDecimal confidence;

    @Column(name = "bounding_box", columnDefinition = "text")
    private String boundingBox;

    @Column(nullable = false, length = 64)
    private String provider = "InsightFace";

    @Column(name = "provider_face_id")
    private String providerFaceId;

    @Enumerated(EnumType.STRING)
    @Column(name = "match_status", nullable = false, length = 32)
    private FaceMatchStatus matchStatus;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    void prePersist() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        if (provider == null || provider.isBlank()) {
            provider = "InsightFace";
        }
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getMediaId() {
        return mediaId;
    }

    public void setMediaId(UUID mediaId) {
        this.mediaId = mediaId;
    }

    public UUID getStudentId() {
        return studentId;
    }

    public void setStudentId(UUID studentId) {
        this.studentId = studentId;
    }

    public String getStudentDisplayName() {
        return studentDisplayName;
    }

    public void setStudentDisplayName(String studentDisplayName) {
        this.studentDisplayName = studentDisplayName;
    }

    public BigDecimal getConfidence() {
        return confidence;
    }

    public void setConfidence(BigDecimal confidence) {
        this.confidence = confidence;
    }

    public String getBoundingBox() {
        return boundingBox;
    }

    public void setBoundingBox(String boundingBox) {
        this.boundingBox = boundingBox;
    }

    public String getProvider() {
        return provider;
    }

    public void setProvider(String provider) {
        this.provider = provider;
    }

    public String getProviderFaceId() {
        return providerFaceId;
    }

    public void setProviderFaceId(String providerFaceId) {
        this.providerFaceId = providerFaceId;
    }

    public FaceMatchStatus getMatchStatus() {
        return matchStatus;
    }

    public void setMatchStatus(FaceMatchStatus matchStatus) {
        this.matchStatus = matchStatus;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
