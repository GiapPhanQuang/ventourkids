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
 * A vehicle slot within an operation plan (EDS-002 §2/§4) — also the field-management unit: the DB
 * dropped the separate {@code operation_groups} table and folded guide/tracker assignment directly
 * onto {@code operation_vehicles} (no doc records this decision; inferred from the current schema).
 * Seeded (empty plate/driver) from {@code booking_version_vehicles} — one row per unit of
 * {@code quantity} — then filled in by the operator during PLANNING. {@code operationPlanId} raw
 * UUID matches OperationCheckpoint's established style in this package (ADR-01 cross-context
 * convention); {@code vehicleId}/{@code tourGuideProfileId} raw UUID because they cross into the
 * Resource Management / Identity bounded contexts (R2/R1 registries).
 */
@Entity
@Table(name = "operation_vehicles")
public class OperationVehicle {
    @Id
    private UUID id;

    @Column(name = "operation_plan_id", nullable = false)
    private UUID operationPlanId;

    /** Seed từ booking_version_vehicles.vehicle_type (text tự do — chưa link registry). */
    @Column(name = "vehicle_type", nullable = false, length = 100)
    private String vehicleType;

    /** FK Vehicle registry (R2) khi operator chọn xe thật; null lúc seed. */
    @Column(name = "vehicle_id")
    private UUID vehicleId;

    @Column(name = "seat_capacity")
    private Integer seatCapacity;

    @Column(name = "plate_number", length = 20)
    private String plateNumber;

    @Column(name = "driver_name", length = 150)
    private String driverName;

    @Column(name = "driver_phone", length = 20)
    private String driverPhone;

    /** FK tour_guide_profiles (R1) — status ACTIVE check enforced ở service khi gán. */
    @Column(name = "tour_guide_profile_id")
    private UUID tourGuideProfileId;

    /** Lookup trackers.device_code (R3) — không phải FK id, khớp cách gán QR-first của registry. */
    @Column(name = "tracker_device_code", length = 50)
    private String trackerDeviceCode;

    /** School bus label from roster import (e.g. "Xe số 01"); not plate / registry. */
    @Column(name = "external_label", length = 80)
    private String externalLabel;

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

    public String getVehicleType() {
        return vehicleType;
    }

    public void setVehicleType(String vehicleType) {
        this.vehicleType = vehicleType;
    }

    public UUID getVehicleId() {
        return vehicleId;
    }

    public void setVehicleId(UUID vehicleId) {
        this.vehicleId = vehicleId;
    }

    public Integer getSeatCapacity() {
        return seatCapacity;
    }

    public void setSeatCapacity(Integer seatCapacity) {
        this.seatCapacity = seatCapacity;
    }

    public String getPlateNumber() {
        return plateNumber;
    }

    public void setPlateNumber(String plateNumber) {
        this.plateNumber = plateNumber;
    }

    public String getDriverName() {
        return driverName;
    }

    public void setDriverName(String driverName) {
        this.driverName = driverName;
    }

    public String getDriverPhone() {
        return driverPhone;
    }

    public void setDriverPhone(String driverPhone) {
        this.driverPhone = driverPhone;
    }

    public UUID getTourGuideProfileId() {
        return tourGuideProfileId;
    }

    public void setTourGuideProfileId(UUID tourGuideProfileId) {
        this.tourGuideProfileId = tourGuideProfileId;
    }

    public String getTrackerDeviceCode() {
        return trackerDeviceCode;
    }

    public void setTrackerDeviceCode(String trackerDeviceCode) {
        this.trackerDeviceCode = trackerDeviceCode;
    }

    public String getExternalLabel() {
        return externalLabel;
    }

    public void setExternalLabel(String externalLabel) {
        this.externalLabel = externalLabel;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
