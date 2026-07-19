package com.ventourkids.features.tracking.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "tracker_assignments")
public class TrackerAssignment {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "device_id", nullable = false)
    private GpsDevice device;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private AssignmentTargetType targetType;

    @Column(nullable = false)
    private UUID targetId;

    private UUID operationPlanId;
    private UUID operationVehicleId;
    private UUID rosterStudentId;
    private UUID assignedByAccountId;
    @Version
    private long version;
    private String selectedTrackerReason;
    private boolean schoolConfirmedAuthorization;
    private boolean active = true;
    private boolean replaced;
    private Instant assignedAt;
    private Instant replacedAt;
    private Instant createdAt;
    private Instant updatedAt;

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        assignedAt = assignedAt == null ? now : assignedAt;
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

    public GpsDevice getDevice() {
        return device;
    }

    public void setDevice(GpsDevice device) {
        this.device = device;
    }

    public AssignmentTargetType getTargetType() {
        return targetType;
    }

    public void setTargetType(AssignmentTargetType targetType) {
        this.targetType = targetType;
    }

    public UUID getTargetId() {
        return targetId;
    }

    public void setTargetId(UUID targetId) {
        this.targetId = targetId;
    }

    public UUID getOperationPlanId() {
        return operationPlanId;
    }

    public void setOperationPlanId(UUID operationPlanId) {
        this.operationPlanId = operationPlanId;
    }

    public UUID getOperationVehicleId() {
        return operationVehicleId;
    }

    public void setOperationVehicleId(UUID operationVehicleId) {
        this.operationVehicleId = operationVehicleId;
    }

    public UUID getRosterStudentId() {
        return rosterStudentId;
    }

    public void setRosterStudentId(UUID rosterStudentId) {
        this.rosterStudentId = rosterStudentId;
    }

    public UUID getAssignedByAccountId() {
        return assignedByAccountId;
    }

    public void setAssignedByAccountId(UUID assignedByAccountId) {
        this.assignedByAccountId = assignedByAccountId;
    }

    public String getSelectedTrackerReason() {
        return selectedTrackerReason;
    }

    public void setSelectedTrackerReason(String selectedTrackerReason) {
        this.selectedTrackerReason = selectedTrackerReason;
    }

    public boolean isSchoolConfirmedAuthorization() {
        return schoolConfirmedAuthorization;
    }

    public void setSchoolConfirmedAuthorization(boolean schoolConfirmedAuthorization) {
        this.schoolConfirmedAuthorization = schoolConfirmedAuthorization;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public boolean isReplaced() {
        return replaced;
    }

    public void setReplaced(boolean replaced) {
        this.replaced = replaced;
    }

    public Instant getReplacedAt() {
        return replacedAt;
    }

    public void setReplacedAt(Instant replacedAt) {
        this.replacedAt = replacedAt;
    }
}
