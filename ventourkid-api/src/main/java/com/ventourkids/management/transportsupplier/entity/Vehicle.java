package com.ventourkids.management.transportsupplier.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Xe của nhà xe (ADR-RESOURCE-03) — master data. KHÔNG có tài xế (dữ liệu theo chuyến,
 * thuộc operation_vehicles). plate_number chuẩn hóa trim+upper ở service. Loại xe không còn là
 * registry riêng (bảng {@code vehicle_types} đã bị bỏ) — {@code type_name}/{@code seat_capacity}/
 * {@code last_updated_price} là cột tự do ngay trên {@code vehicles}, tự do nhập theo từng xe.
 */
@Entity
@Table(name = "vehicles")
public class Vehicle {
    @Id
    private UUID id;

    @Column(name = "plate_number", nullable = false, unique = true, length = 20)
    private String plateNumber;

    @Column(name = "type_name", length = 100)
    private String typeName;

    @Column(name = "seat_capacity")
    private Integer seatCapacity;

    @Column(name = "last_updated_price", precision = 14, scale = 2)
    private BigDecimal lastUpdatedPrice;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "provider_id", nullable = false)
    private TransportProvider provider;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private VehicleStatus status = VehicleStatus.ACTIVE;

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

    public String getPlateNumber() {
        return plateNumber;
    }

    public void setPlateNumber(String plateNumber) {
        this.plateNumber = plateNumber;
    }

    public String getTypeName() {
        return typeName;
    }

    public void setTypeName(String typeName) {
        this.typeName = typeName;
    }

    public Integer getSeatCapacity() {
        return seatCapacity;
    }

    public void setSeatCapacity(Integer seatCapacity) {
        this.seatCapacity = seatCapacity;
    }

    public BigDecimal getLastUpdatedPrice() {
        return lastUpdatedPrice;
    }

    public void setLastUpdatedPrice(BigDecimal lastUpdatedPrice) {
        this.lastUpdatedPrice = lastUpdatedPrice;
    }

    public TransportProvider getProvider() {
        return provider;
    }

    public void setProvider(TransportProvider provider) {
        this.provider = provider;
    }

    public VehicleStatus getStatus() {
        return status;
    }

    public void setStatus(VehicleStatus status) {
        this.status = status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
