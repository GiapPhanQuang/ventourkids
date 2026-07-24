package com.ventourkids.management.operationplan.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** Operator thêm dòng xe ngoài phần seed từ đề xuất (vd nhà trường bổ sung xe riêng). */
public class CreateOperationVehicleRequest {
    @NotBlank
    @Size(max = 100)
    private String vehicleType;

    @Positive
    private Integer seatCapacity;

    public String getVehicleType() {
        return vehicleType;
    }

    public void setVehicleType(String vehicleType) {
        this.vehicleType = vehicleType;
    }

    public Integer getSeatCapacity() {
        return seatCapacity;
    }

    public void setSeatCapacity(Integer seatCapacity) {
        this.seatCapacity = seatCapacity;
    }
}
