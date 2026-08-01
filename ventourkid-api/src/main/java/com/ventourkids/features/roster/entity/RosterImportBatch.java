package com.ventourkids.features.roster.entity;

import com.ventourkids.features.booking.entity.Booking;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Tracks one uploaded roster file and its booking-scoped import outcome.
 */
@Entity
@Table(name = "roster_import_batches")
public class RosterImportBatch {
    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_id", nullable = false)
    private Booking booking;

    @Column(name = "school_id", nullable = false)
    private UUID schoolId;

    @Column(name = "uploaded_by_account_id")
    private UUID uploadedByAccountId;

    @Column(name = "file_name", nullable = false)
    private String fileName;

    @Column(name = "file_hash", nullable = false, length = 128)
    private String fileHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private RosterImportStatus status = RosterImportStatus.STARTED;

    @Column(name = "total_rows", nullable = false)
    private int totalRows;

    @Column(name = "success_rows", nullable = false)
    private int successRows;

    @Column(name = "failed_rows", nullable = false)
    private int failedRows;

    @Column(name = "failure_code", length = 80)
    private String failureCode;

    @Column(name = "retention_expires_at", nullable = false)
    private Instant retentionExpiresAt;

    @Column(name = "anonymized_at")
    private Instant anonymizedAt;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt = Instant.now();

    @Column(name = "completed_at")
    private Instant completedAt;

    @OneToMany(mappedBy = "importBatch")
    private List<BookingRosterStudent> rosterStudents = new ArrayList<>();

    protected RosterImportBatch() {
    }

    public RosterImportBatch(Booking booking, UUID schoolId, UUID uploadedByAccountId, String fileName,
                             String fileHash, Instant retentionExpiresAt) {
        this.id = UUID.randomUUID();
        this.booking = booking;
        this.schoolId = schoolId;
        this.uploadedByAccountId = uploadedByAccountId;
        this.fileName = fileName;
        this.fileHash = fileHash;
        this.retentionExpiresAt = retentionExpiresAt;
    }

    public void complete(RosterImportStatus status, int totalRows, int successRows, int failedRows,
                         String failureCode) {
        this.status = status;
        this.totalRows = totalRows;
        this.successRows = successRows;
        this.failedRows = failedRows;
        this.failureCode = failureCode;
        this.completedAt = Instant.now();
    }

    public void anonymize(Instant anonymizedAt) {
        this.status = RosterImportStatus.ANONYMIZED;
        this.anonymizedAt = anonymizedAt;
    }

    /**
     * Đưa 1 batch FAILED cũ (cùng booking/school/file_hash) về lại STARTED để retry — dùng thay vì
     * insert dòng mới, vì {@code uk_roster_import_file} (booking_id, school_id, file_hash) là unique
     * constraint ở DB, không phân biệt status, nên 2 batch cùng file không thể cùng tồn tại dù batch
     * cũ đã FAILED và chưa lưu dòng dữ liệu nào.
     */
    public void resetForRetry(UUID uploadedByAccountId, String fileName, Instant retentionExpiresAt) {
        this.status = RosterImportStatus.STARTED;
        this.totalRows = 0;
        this.successRows = 0;
        this.failedRows = 0;
        this.failureCode = null;
        this.completedAt = null;
        this.startedAt = Instant.now();
        this.uploadedByAccountId = uploadedByAccountId;
        this.fileName = fileName;
        this.retentionExpiresAt = retentionExpiresAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getBookingId() {
        return booking.getId();
    }

    public Booking getBooking() {
        return booking;
    }

    public UUID getSchoolId() {
        return schoolId;
    }

    public UUID getUploadedByAccountId() {
        return uploadedByAccountId;
    }

    public String getFileHash() {
        return fileHash;
    }

    public RosterImportStatus getStatus() {
        return status;
    }

    public int getTotalRows() {
        return totalRows;
    }

    public int getSuccessRows() {
        return successRows;
    }

    public int getFailedRows() {
        return failedRows;
    }

    public String getFailureCode() {
        return failureCode;
    }

    public Instant getRetentionExpiresAt() {
        return retentionExpiresAt;
    }
}
