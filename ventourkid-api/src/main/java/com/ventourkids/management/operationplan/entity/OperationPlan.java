package com.ventourkids.management.operationplan.entity;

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
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Operation plan for a confirmed booking. Columns align with {@code operation_plans}
 * in the 51-table schema (planned_date / roster_locked_at / lead / JSONB blobs).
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

    /** Ngày vận hành (tách khỏi cam kết thương mại). */
    @Column(name = "planned_date")
    private LocalDate plannedDate;

    /** Mốc chốt danh sách; sau mốc trường hết quyền re-import. */
    @Column(name = "roster_locked_at")
    private Instant rosterLockedAt;

    /** BR-55 — khi sĩ số được xác nhận (School Rep online hoặc Ops phone proxy). */
    @Column(name = "school_roster_confirmed_at")
    private Instant schoolRosterConfirmedAt;

    @Column(name = "school_roster_confirmed_by")
    private UUID schoolRosterConfirmedBy;

    /** {@code SCHOOL_ONLINE} | {@code PHONE_PROXY} */
    @Column(name = "school_roster_confirmation_channel", length = 32)
    private String schoolRosterConfirmationChannel;

    @Column(name = "school_roster_confirmation_note")
    private String schoolRosterConfirmationNote;

    /** Operator sở hữu plan (self-claim). */
    @Column(name = "pretrip_checklist_confirmed_at")
    private Instant pretripChecklistConfirmedAt;

    @Column(name = "pretrip_checklist_confirmed_by")
    private UUID pretripChecklistConfirmedBy;

    @Column(name = "lead_operator_staff_profile_id")
    private UUID leadOperatorStaffProfileId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "tracking_policy", columnDefinition = "jsonb")
    private Map<String, Object> trackingPolicy = new HashMap<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "prep_tasks", columnDefinition = "jsonb")
    private List<OperationPrepTaskItem> prepTasks = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "staff", columnDefinition = "jsonb")
    private List<Map<String, Object>> staff = new ArrayList<>();

    /** Bảo hiểm du lịch (G16) — chỉ là các file scan/PDF đã upload, không có bảng riêng (2026-07-24). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "insurance_documents", columnDefinition = "jsonb")
    private List<InsuranceDocument> insuranceDocuments = new ArrayList<>();

    /** Immutable-at-send consent notice package; version and text are snapshotted per invitation. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "parent_consent_package", columnDefinition = "jsonb")
    private Map<String, Object> parentConsentPackage = new HashMap<>();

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

    public LocalDate getPlannedDate() {
        return plannedDate;
    }

    public void setPlannedDate(LocalDate plannedDate) {
        this.plannedDate = plannedDate;
    }

    public Instant getRosterLockedAt() {
        return rosterLockedAt;
    }

    public Map<String, Object> getParentConsentPackage() { return parentConsentPackage; }
    public void setParentConsentPackage(Map<String, Object> parentConsentPackage) {
        this.parentConsentPackage = parentConsentPackage == null ? new HashMap<>() : new HashMap<>(parentConsentPackage);
    }

    public void setRosterLockedAt(Instant rosterLockedAt) {
        this.rosterLockedAt = rosterLockedAt;
    }

    public Instant getSchoolRosterConfirmedAt() {
        return schoolRosterConfirmedAt;
    }

    public void setSchoolRosterConfirmedAt(Instant schoolRosterConfirmedAt) {
        this.schoolRosterConfirmedAt = schoolRosterConfirmedAt;
    }

    public UUID getSchoolRosterConfirmedBy() {
        return schoolRosterConfirmedBy;
    }

    public void setSchoolRosterConfirmedBy(UUID schoolRosterConfirmedBy) {
        this.schoolRosterConfirmedBy = schoolRosterConfirmedBy;
    }

    public String getSchoolRosterConfirmationChannel() {
        return schoolRosterConfirmationChannel;
    }

    public void setSchoolRosterConfirmationChannel(String schoolRosterConfirmationChannel) {
        this.schoolRosterConfirmationChannel = schoolRosterConfirmationChannel;
    }

    public String getSchoolRosterConfirmationNote() {
        return schoolRosterConfirmationNote;
    }

    public void setSchoolRosterConfirmationNote(String schoolRosterConfirmationNote) {
        this.schoolRosterConfirmationNote = schoolRosterConfirmationNote;
    }

    public Instant getPretripChecklistConfirmedAt() {
        return pretripChecklistConfirmedAt;
    }

    public void setPretripChecklistConfirmedAt(Instant pretripChecklistConfirmedAt) {
        this.pretripChecklistConfirmedAt = pretripChecklistConfirmedAt;
    }

    public UUID getPretripChecklistConfirmedBy() {
        return pretripChecklistConfirmedBy;
    }

    public void setPretripChecklistConfirmedBy(UUID pretripChecklistConfirmedBy) {
        this.pretripChecklistConfirmedBy = pretripChecklistConfirmedBy;
    }

    public UUID getLeadOperatorStaffProfileId() {
        return leadOperatorStaffProfileId;
    }

    public void setLeadOperatorStaffProfileId(UUID leadOperatorStaffProfileId) {
        this.leadOperatorStaffProfileId = leadOperatorStaffProfileId;
    }

    public Map<String, Object> getTrackingPolicy() {
        return trackingPolicy;
    }

    public void setTrackingPolicy(Map<String, Object> trackingPolicy) {
        this.trackingPolicy = trackingPolicy != null ? trackingPolicy : new HashMap<>();
    }

    public List<OperationPrepTaskItem> getPrepTasks() {
        return prepTasks;
    }

    public void setPrepTasks(List<OperationPrepTaskItem> prepTasks) {
        this.prepTasks = prepTasks != null ? prepTasks : new ArrayList<>();
    }

    public List<Map<String, Object>> getStaff() {
        return staff;
    }

    public void setStaff(List<Map<String, Object>> staff) {
        this.staff = staff != null ? staff : new ArrayList<>();
    }

    public List<InsuranceDocument> getInsuranceDocuments() {
        return insuranceDocuments;
    }

    public void setInsuranceDocuments(List<InsuranceDocument> insuranceDocuments) {
        this.insuranceDocuments = insuranceDocuments != null ? insuranceDocuments : new ArrayList<>();
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
