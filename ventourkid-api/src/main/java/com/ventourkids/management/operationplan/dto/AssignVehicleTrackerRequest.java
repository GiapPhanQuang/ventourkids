package com.ventourkids.management.operationplan.dto;

/** deviceCode blank/null → bỏ gán tracker khỏi xe. Gán mới validate registry AVAILABLE (R3) ở service. */
public class AssignVehicleTrackerRequest {
    private String deviceCode;

    public String getDeviceCode() {
        return deviceCode;
    }

    public void setDeviceCode(String deviceCode) {
        this.deviceCode = deviceCode;
    }
}
