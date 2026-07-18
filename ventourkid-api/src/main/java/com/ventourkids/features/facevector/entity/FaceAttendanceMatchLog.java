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
@Table(name = "face_attendance_match_log")
public class FaceAttendanceMatchLog {
    @Id
    private UUID id;

    @Column(name = "tour_id", nullable = false)
    private UUID tourId;

    @Column(name = "school_id", nullable = false)
    private UUID schoolId;

    @Column(name = "checkpoint_id")
    private UUID checkpointId;

    @Column(name = "attendance_session_id")
    private UUID attendanceSessionId;

    @Column(name = "input_image_url", columnDefinition = "TEXT")
    private String inputImageUrl;

    @Column(name = "detected_roster_student_id")
    private UUID detectedRosterStudentId;

    @Column(name = "matched_roster_student_id")
    private UUID matchedRosterStudentId;

    @Column(precision = 8, scale = 6)
    private BigDecimal confidence;

    @Column(nullable = false, length = 30)
    private String result;

    @Column(name = "processed_by")
    private UUID processedBy;

    @Column(name = "processing_time_ms")
    private Integer processingTimeMs;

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

    public UUID getSchoolId() {
        return schoolId;
    }

    public void setSchoolId(UUID schoolId) {
        this.schoolId = schoolId;
    }

    public UUID getCheckpointId() {
        return checkpointId;
    }

    public void setCheckpointId(UUID checkpointId) {
        this.checkpointId = checkpointId;
    }

    public UUID getAttendanceSessionId() {
        return attendanceSessionId;
    }

    public void setAttendanceSessionId(UUID attendanceSessionId) {
        this.attendanceSessionId = attendanceSessionId;
    }

    public String getInputImageUrl() {
        return inputImageUrl;
    }

    public void setInputImageUrl(String inputImageUrl) {
        this.inputImageUrl = inputImageUrl;
    }

    public UUID getDetectedRosterStudentId() {
        return detectedRosterStudentId;
    }

    public void setDetectedRosterStudentId(UUID detectedRosterStudentId) {
        this.detectedRosterStudentId = detectedRosterStudentId;
    }

    public UUID getMatchedRosterStudentId() {
        return matchedRosterStudentId;
    }

    public void setMatchedRosterStudentId(UUID matchedRosterStudentId) {
        this.matchedRosterStudentId = matchedRosterStudentId;
    }

    public BigDecimal getConfidence() {
        return confidence;
    }

    public void setConfidence(BigDecimal confidence) {
        this.confidence = confidence;
    }

    public String getResult() {
        return result;
    }

    public void setResult(String result) {
        this.result = result;
    }

    public UUID getProcessedBy() {
        return processedBy;
    }

    public void setProcessedBy(UUID processedBy) {
        this.processedBy = processedBy;
    }

    public Integer getProcessingTimeMs() {
        return processingTimeMs;
    }

    public void setProcessingTimeMs(Integer processingTimeMs) {
        this.processingTimeMs = processingTimeMs;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
