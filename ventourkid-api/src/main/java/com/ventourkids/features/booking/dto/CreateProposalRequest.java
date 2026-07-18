package com.ventourkids.features.booking.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import com.ventourkids.management.activity.entity.ActivityKind;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Proposal/quotation input. Redesigned 2026-07-06: dropped paymentDueDate and proposalValidUntil
 * (not in erd_v1), renamed paymentTerms → otherInfo, deposit is entered as a percentage
 * (depositPercent) with depositAmount computed = pricePerStudent × numberOfStudents × percent/100,
 * added vehicles, and itinerary items linking catalog activities to the proposal.
 */
public class CreateProposalRequest {
    @Min(1)
    private int numberOfStudents;

    private int numberOfTourGuides;

    private int numberOfTrackers;

    /**
     * @deprecated dùng {@link #vehicles} (nhiều loại xe/chuyến). Vẫn nhận để tương thích client cũ;
     *     khi có {@code vehicles} thì bỏ qua 2 field này (server tự tổng hợp lại).
     */
    @Deprecated
    private int numberOfVehicles;

    /** @deprecated xem {@link #vehicles}. */
    @Deprecated
    private String vehicleType;

    /** Danh sách xe (nhiều loại) — ADR-BOOKING-multiple-vehicle-types-in-proposal. Có thể rỗng. */
    @Valid
    private List<VehicleLine> vehicles;

    @NotNull
    @Positive
    private BigDecimal pricePerStudent;

    /** Deposit as a percentage greater than 0 and at most 100; computed server-side. */
    @NotNull
    @Positive
    @DecimalMax("100")
    private BigDecimal depositPercent;

    private String otherInfo;

    /** Itinerary activities selected for this proposal (may be empty). */
    @Valid
    private List<ItineraryItem> itineraryItems;

    /** Một dòng xe: loại xe (text tự do) + số lượng + ghi chú tuỳ chọn. */
    public static class VehicleLine {
        @NotNull
        private String vehicleType;

        @Min(1)
        private int quantity = 1;

        private String note;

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
    }

    /** One itinerary slot. NORMAL references catalog activity; PICKUP/DROPOFF are school slots. */
    public static class ItineraryItem {
        private ActivityKind kind = ActivityKind.NORMAL;

        private UUID activityId;

        private Instant startDatetime;

        public ActivityKind getKind() {
            return kind;
        }

        public void setKind(ActivityKind kind) {
            this.kind = kind;
        }

        public UUID getActivityId() {
            return activityId;
        }

        public void setActivityId(UUID activityId) {
            this.activityId = activityId;
        }

        public Instant getStartDatetime() {
            return startDatetime;
        }

        public void setStartDatetime(Instant startDatetime) {
            this.startDatetime = startDatetime;
        }
    }

    public int getNumberOfStudents() {
        return numberOfStudents;
    }

    public void setNumberOfStudents(int numberOfStudents) {
        this.numberOfStudents = numberOfStudents;
    }

    public int getNumberOfTourGuides() {
        return numberOfTourGuides;
    }

    public void setNumberOfTourGuides(int numberOfTourGuides) {
        this.numberOfTourGuides = numberOfTourGuides;
    }

    public int getNumberOfTrackers() {
        return numberOfTrackers;
    }

    public void setNumberOfTrackers(int numberOfTrackers) {
        this.numberOfTrackers = numberOfTrackers;
    }

    public int getNumberOfVehicles() {
        return numberOfVehicles;
    }

    public void setNumberOfVehicles(int numberOfVehicles) {
        this.numberOfVehicles = numberOfVehicles;
    }

    public String getVehicleType() {
        return vehicleType;
    }

    public void setVehicleType(String vehicleType) {
        this.vehicleType = vehicleType;
    }

    public List<VehicleLine> getVehicles() {
        return vehicles;
    }

    public void setVehicles(List<VehicleLine> vehicles) {
        this.vehicles = vehicles;
    }

    public BigDecimal getPricePerStudent() {
        return pricePerStudent;
    }

    public void setPricePerStudent(BigDecimal pricePerStudent) {
        this.pricePerStudent = pricePerStudent;
    }

    public BigDecimal getDepositPercent() {
        return depositPercent;
    }

    public void setDepositPercent(BigDecimal depositPercent) {
        this.depositPercent = depositPercent;
    }

    public String getOtherInfo() {
        return otherInfo;
    }

    public void setOtherInfo(String otherInfo) {
        this.otherInfo = otherInfo;
    }

    public List<ItineraryItem> getItineraryItems() {
        return itineraryItems;
    }

    public void setItineraryItems(List<ItineraryItem> itineraryItems) {
        this.itineraryItems = itineraryItems;
    }
}
