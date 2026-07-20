package com.ventourkids.management.operationplan.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Minimal Operation Plan stub created when a booking is confirmed (BR-30 — an operation plan may
 * only exist for a CONFIRMED booking). Deliberately thin: it gives the Tour Operations module a
 * row to hook onto (itinerary, vehicle/guide assignments, attendance... per BR-31) without that
 * module existing yet. Cross-context references (booking, version) are raw UUIDs, matching the
 * Booking bounded-context convention (ADR-01/ADR-02).
 */
@Entity
@Table(name = "operation_plans")
public class OperationPlan {
    @Id
    private UUID id;

    @Column(name = "booking_id", nullable = false, unique = true)
    private UUID bookingId;

    @Column(name = "booking_version_id")
    private UUID bookingVersionId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private OperationPlanStatus status = OperationPlanStatus.PENDING_PLANNING;

    /** Ngày vận hành (tách khỏi cam kết thương mại — dời ngày do thời tiết không đụng hợp đồng). V44. */
    @Column(name = "planned_date")
    private java.time.LocalDate plannedDate;

    /** Mốc chốt danh sách; sau mốc trường hết quyền re-import. V44 (dùng ở slice sau). */
    @Column(name = "roster_locked_at")
    private Instant rosterLockedAt;

    /** Operator sở hữu plan (self-claim). V44 (dùng ở slice self-claim). */
    @Column(name = "lead_operator_staff_profile_id")
    private UUID leadOperatorStaffProfileId;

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

    public UUID getBookingId() {
        return bookingId;
    }

    public void setBookingId(UUID bookingId) {
        this.bookingId = bookingId;
    }

    public UUID getBookingVersionId() {
        return bookingVersionId;
    }

    public void setBookingVersionId(UUID bookingVersionId) {
        this.bookingVersionId = bookingVersionId;
    }

    public OperationPlanStatus getStatus() {
        return status;
    }

    public void setStatus(OperationPlanStatus status) {
        this.status = status;
    }

    public java.time.LocalDate getPlannedDate() {
        return plannedDate;
    }

    public void setPlannedDate(java.time.LocalDate plannedDate) {
        this.plannedDate = plannedDate;
    }

    public Instant getRosterLockedAt() {
        return rosterLockedAt;
    }

    public void setRosterLockedAt(Instant rosterLockedAt) {
        this.rosterLockedAt = rosterLockedAt;
    }

    public UUID getLeadOperatorStaffProfileId() {
        return leadOperatorStaffProfileId;
    }

    public void setLeadOperatorStaffProfileId(UUID leadOperatorStaffProfileId) {
        this.leadOperatorStaffProfileId = leadOperatorStaffProfileId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
