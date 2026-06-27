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
 * Tracks one uploaded roster file and its import outcome.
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

    @Column(name = "created_classes", nullable = false)
    private int createdClasses;

    @Column(name = "failure_code", length = 80)
    private String failureCode;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt = Instant.now();

    @Column(name = "completed_at")
    private Instant completedAt;

    @OneToMany(mappedBy = "importBatch")
    private List<BookingRosterStudent> rosterStudents = new ArrayList<>();

    /**
     * Creates an empty JPA import batch instance.
     */
    protected RosterImportBatch() {
    }

    /**
     * Creates a new started batch for an uploaded file.
     *
     * @param bookingId           booking identifier
     * @param schoolId            owning school identifier
     * @param uploadedByAccountId actor account identifier
     * @param fileName            safe original file name
     * @param fileHash            SHA-256 hash of the file bytes
     */
    public RosterImportBatch(Booking booking, UUID schoolId, UUID uploadedByAccountId, String fileName, String fileHash) {
        this.id = UUID.randomUUID();
        this.booking = booking;
        this.schoolId = schoolId;
        this.uploadedByAccountId = uploadedByAccountId;
        this.fileName = fileName;
        this.fileHash = fileHash;
    }

    /**
     * Completes the batch with final counters and status.
     *
     * @param status         final status
     * @param totalRows      parsed row count
     * @param successRows    persisted row count
     * @param failedRows     failed row count
     * @param createdClasses number of classes created
     * @param failureCode    optional failure code
     */
    public void complete(RosterImportStatus status, int totalRows, int successRows, int failedRows, int createdClasses,
                         String failureCode) {
        this.status = status;
        this.totalRows = totalRows;
        this.successRows = successRows;
        this.failedRows = failedRows;
        this.createdClasses = createdClasses;
        this.failureCode = failureCode;
        this.completedAt = Instant.now();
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

    public RosterImportStatus getStatus() {
        return status;
    }
}
