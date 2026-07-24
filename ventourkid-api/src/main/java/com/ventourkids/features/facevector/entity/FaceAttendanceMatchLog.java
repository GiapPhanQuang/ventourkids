package com.ventourkids.features.facevector.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Legacy face attendance match log — table dropped. Writers should use
 * {@link com.ventourkids.features.identity.entity.AuditLog} with domain=ATTENDANCE.
 * Stub retained for compile compatibility.
 */
public class FaceAttendanceMatchLog {

    private UUID id;
    private UUID tourId;
    private UUID schoolId;
    private UUID checkpointId;
    private UUID attendanceSessionId;
    private String inputImageUrl;
    private UUID detectedRosterStudentId;
    private UUID matchedRosterStudentId;
    private BigDecimal confidence;
    private String result;
    private UUID processedBy;
    private Integer processingTimeMs;
    private Instant createdAt;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getTourId() { return tourId; }
    public void setTourId(UUID tourId) { this.tourId = tourId; }
    public UUID getSchoolId() { return schoolId; }
    public void setSchoolId(UUID schoolId) { this.schoolId = schoolId; }
    public UUID getCheckpointId() { return checkpointId; }
    public void setCheckpointId(UUID checkpointId) { this.checkpointId = checkpointId; }
    public UUID getAttendanceSessionId() { return attendanceSessionId; }
    public void setAttendanceSessionId(UUID attendanceSessionId) { this.attendanceSessionId = attendanceSessionId; }
    public String getInputImageUrl() { return inputImageUrl; }
    public void setInputImageUrl(String inputImageUrl) { this.inputImageUrl = inputImageUrl; }
    public UUID getDetectedRosterStudentId() { return detectedRosterStudentId; }
    public void setDetectedRosterStudentId(UUID detectedRosterStudentId) { this.detectedRosterStudentId = detectedRosterStudentId; }
    public UUID getMatchedRosterStudentId() { return matchedRosterStudentId; }
    public void setMatchedRosterStudentId(UUID matchedRosterStudentId) { this.matchedRosterStudentId = matchedRosterStudentId; }
    public BigDecimal getConfidence() { return confidence; }
    public void setConfidence(BigDecimal confidence) { this.confidence = confidence; }
    public String getResult() { return result; }
    public void setResult(String result) { this.result = result; }
    public UUID getProcessedBy() { return processedBy; }
    public void setProcessedBy(UUID processedBy) { this.processedBy = processedBy; }
    public Integer getProcessingTimeMs() { return processingTimeMs; }
    public void setProcessingTimeMs(Integer processingTimeMs) { this.processingTimeMs = processingTimeMs; }
    public Instant getCreatedAt() { return createdAt; }
}
