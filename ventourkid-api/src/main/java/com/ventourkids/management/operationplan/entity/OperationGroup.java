package com.ventourkids.management.operationplan.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Field-management unit (a bus-load of students + adults) created by the operator during PLANNING
 * (EDS-002 §2/§4) — never seeded, operator-created only. {@code operation_groups.id} is F1's
 * {@code group_id}. All FK-shaped fields are raw UUID: {@code operationPlanId}/{@code operationVehicleId}
 * match OperationCheckpoint's established same-package style; {@code tourGuideProfileId} crosses
 * into the identity/resource-management bounded context (R1 registry, ADR-01 convention).
 */
@Entity
@Table(name = "operation_groups")
public class OperationGroup {
    @Id
    private UUID id;

    @Column(name = "operation_plan_id", nullable = false)
    private UUID operationPlanId;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(name = "operation_vehicle_id")
    private UUID operationVehicleId;

    /** FK tour_guide_profiles (R1) — status ACTIVE check enforced ở service khi gán. */
    @Column(name = "tour_guide_profile_id")
    private UUID tourGuideProfileId;

    /** GV trường cử đi kèm nhóm — text tự do (module Teacher hoãn, chưa có registry). */
    @Column(name = "teacher_name", length = 150)
    private String teacherName;

    @Column(name = "teacher_phone", length = 20)
    private String teacherPhone;

    /** Lookup trackers.device_code (R3) — không phải FK id, khớp cách gán QR-first của registry. */
    @Column(name = "tracker_device_code", length = 50)
    private String trackerDeviceCode;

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

    public UUID getOperationPlanId() {
        return operationPlanId;
    }

    public void setOperationPlanId(UUID operationPlanId) {
        this.operationPlanId = operationPlanId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public UUID getOperationVehicleId() {
        return operationVehicleId;
    }

    public void setOperationVehicleId(UUID operationVehicleId) {
        this.operationVehicleId = operationVehicleId;
    }

    public UUID getTourGuideProfileId() {
        return tourGuideProfileId;
    }

    public void setTourGuideProfileId(UUID tourGuideProfileId) {
        this.tourGuideProfileId = tourGuideProfileId;
    }

    public String getTeacherName() {
        return teacherName;
    }

    public void setTeacherName(String teacherName) {
        this.teacherName = teacherName;
    }

    public String getTeacherPhone() {
        return teacherPhone;
    }

    public void setTeacherPhone(String teacherPhone) {
        this.teacherPhone = teacherPhone;
    }

    public String getTrackerDeviceCode() {
        return trackerDeviceCode;
    }

    public void setTrackerDeviceCode(String trackerDeviceCode) {
        this.trackerDeviceCode = trackerDeviceCode;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
