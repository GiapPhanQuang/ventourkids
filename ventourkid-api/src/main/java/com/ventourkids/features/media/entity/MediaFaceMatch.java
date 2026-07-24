package com.ventourkids.features.media.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Legacy media face match entity — table dropped. Face matches now stored as JSONB on tour_media.face_matches.
 * Stub retained for compile and mapper compatibility.
 */
public class MediaFaceMatch {

    private UUID id;
    private TourMedia media;
    private UUID studentId;
    private String studentDisplayName;
    private BigDecimal confidence;
    private String boundingBox;
    private String provider = "InsightFace";
    private String providerFaceId;
    private FaceMatchStatus matchStatus;
    private Instant createdAt;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public TourMedia getMedia() { return media; }
    public void setMedia(TourMedia media) { this.media = media; }
    public UUID getStudentId() { return studentId; }
    public void setStudentId(UUID studentId) { this.studentId = studentId; }
    public String getStudentDisplayName() { return studentDisplayName; }
    public void setStudentDisplayName(String name) { this.studentDisplayName = name; }
    public BigDecimal getConfidence() { return confidence; }
    public void setConfidence(BigDecimal confidence) { this.confidence = confidence; }
    public String getBoundingBox() { return boundingBox; }
    public void setBoundingBox(String boundingBox) { this.boundingBox = boundingBox; }
    public String getProvider() { return provider; }
    public void setProvider(String provider) { this.provider = provider; }
    public String getProviderFaceId() { return providerFaceId; }
    public void setProviderFaceId(String providerFaceId) { this.providerFaceId = providerFaceId; }
    public FaceMatchStatus getMatchStatus() { return matchStatus; }
    public void setMatchStatus(FaceMatchStatus matchStatus) { this.matchStatus = matchStatus; }
    public Instant getCreatedAt() { return createdAt; }
}
