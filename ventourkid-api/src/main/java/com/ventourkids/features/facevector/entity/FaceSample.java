package com.ventourkids.features.facevector.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(schema = "face_vector", name = "face_sample")
public class FaceSample {
    @Id
    private UUID id;

    @Column(name = "face_profile_id", nullable = false)
    private UUID faceProfileId;

    @Column(name = "image_url", nullable = false, columnDefinition = "TEXT")
    private String imageUrl;

    @Column(name = "storage_provider", nullable = false, length = 50)
    private String storageProvider = "S3";

    @Column(length = 30)
    private String pose;

    @Column(name = "quality_score", precision = 8, scale = 4)
    private BigDecimal qualityScore;

    @Column(name = "blur_score", precision = 8, scale = 4)
    private BigDecimal blurScore;

    @Column(name = "brightness_score", precision = 8, scale = 4)
    private BigDecimal brightnessScore;

    @Column(name = "is_accepted", nullable = false)
    private boolean accepted;

    @Column(name = "captured_by")
    private UUID capturedBy;

    @Column(name = "captured_at", nullable = false)
    private Instant capturedAt;

    @PrePersist
    void prePersist() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (capturedAt == null) {
            capturedAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getFaceProfileId() {
        return faceProfileId;
    }

    public void setFaceProfileId(UUID faceProfileId) {
        this.faceProfileId = faceProfileId;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public void setImageUrl(String imageUrl) {
        this.imageUrl = imageUrl;
    }

    public String getStorageProvider() {
        return storageProvider;
    }

    public void setStorageProvider(String storageProvider) {
        this.storageProvider = storageProvider;
    }

    public String getPose() {
        return pose;
    }

    public void setPose(String pose) {
        this.pose = pose;
    }

    public BigDecimal getQualityScore() {
        return qualityScore;
    }

    public void setQualityScore(BigDecimal qualityScore) {
        this.qualityScore = qualityScore;
    }

    public BigDecimal getBlurScore() {
        return blurScore;
    }

    public void setBlurScore(BigDecimal blurScore) {
        this.blurScore = blurScore;
    }

    public BigDecimal getBrightnessScore() {
        return brightnessScore;
    }

    public void setBrightnessScore(BigDecimal brightnessScore) {
        this.brightnessScore = brightnessScore;
    }

    public boolean isAccepted() {
        return accepted;
    }

    public void setAccepted(boolean accepted) {
        this.accepted = accepted;
    }

    public UUID getCapturedBy() {
        return capturedBy;
    }

    public void setCapturedBy(UUID capturedBy) {
        this.capturedBy = capturedBy;
    }

    public Instant getCapturedAt() {
        return capturedAt;
    }

    public void setCapturedAt(Instant capturedAt) {
        this.capturedAt = capturedAt;
    }
}
