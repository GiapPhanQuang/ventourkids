package com.ventourkids.management.operationplan.dto;

import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** Điền dần biển số/tài xế trong lúc PLANNING — không đổi vehicleType (đổi loại = xoá dòng, tạo lại). */
public class UpdateOperationVehicleRequest {
    @Positive
    private Integer seatCapacity;

    @Size(max = 20)
    private String plateNumber;

    @Size(max = 150)
    private String driverName;

    @Size(max = 20)
    private String driverPhone;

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
}
