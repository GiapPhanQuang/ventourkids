package com.ventourkids.features.booking.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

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

    private int numberOfVehicles;

    private String vehicleType;

    @NotNull
    @Positive
    private BigDecimal pricePerStudent;

    /** Deposit as a percentage (0–100); depositAmount is computed from it server-side. */
    @NotNull
    @Positive
    private BigDecimal depositPercent;

    private String otherInfo;

    /** Itinerary activities selected for this proposal (may be empty). */
    @Valid
    private List<ItineraryItem> itineraryItems;

    /** One activity slot in the itinerary — references a catalog activity_templates row. */
    public static class ItineraryItem {
        @NotNull
        private UUID activityId;

        private Instant startDatetime;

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
