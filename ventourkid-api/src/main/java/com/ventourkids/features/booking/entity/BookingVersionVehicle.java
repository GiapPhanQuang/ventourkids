package com.ventourkids.features.booking.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.util.UUID;

/**
 * Một dòng xe trong đề xuất — cho phép NHIỀU loại xe khác nhau trong cùng một chuyến
 * (ADR-BOOKING-multiple-vehicle-types-in-proposal, Option B). Ví dụ: 2 xe 45 chỗ cho học sinh +
 * 1 xe 16 chỗ cho giáo viên. Snapshot theo version (bất biến như các field đề xuất khác).
 *
 * <p>{@code vehicleType} là text tự do ở Phase này (nhất quán với quyết định grade tự do);
 * nâng cấp lên FK {@code vehicle_types} khi module catalog xe được làm thật (ERD đã chừa sẵn).</p>
 */
@Entity
@Table(name = "booking_version_vehicles")
public class BookingVersionVehicle {
    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_version_id", nullable = false)
    private BookingVersion bookingVersion;

    @Column(name = "vehicle_type", nullable = false, length = 100)
    private String vehicleType;

    @Column(nullable = false)
    private int quantity;

    /** Ghi chú tuỳ chọn cho dòng xe (vd: "dành cho học sinh", "xe có điều hoà"). */
    @Column(length = 300)
    private String note;

    /** Thứ tự hiển thị do sale nhập — giữ nguyên trên đề xuất/hợp đồng. */
    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @PrePersist
    void prePersist() {
        if (id == null) {
            id = UUID.randomUUID();
        }
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public BookingVersion getBookingVersion() {
        return bookingVersion;
    }

    public void setBookingVersion(BookingVersion bookingVersion) {
        this.bookingVersion = bookingVersion;
    }

    public String getVehicleType() {
        return vehicleType;
    }

    public void setVehicleType(String vehicleType) {
        this.vehicleType = vehicleType;
    }

    public int getQuantity() {
        return quantity;
    }

    public void setQuantity(int quantity) {
        this.quantity = quantity;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }
}
