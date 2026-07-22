package com.ventourkids.management.transportsupplier.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

public class CreateVehicleRequest {
    @NotBlank
    @Size(max = 20)
    private String plateNumber;

    @NotBlank
    @Size(max = 100)
    private String typeName;

    @NotNull
    @Positive
    private Integer seatCapacity;

    private BigDecimal lastUpdatedPrice;

    @NotNull
    private UUID providerId;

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

    public UUID getProviderId() {
        return providerId;
    }

    public void setProviderId(UUID providerId) {
        this.providerId = providerId;
    }
}
