package com.ventourkids.features.tracking.dto;

public record DeviceProvisioningResponse(
        GpsDeviceDto device,
        DeviceCredentialProvisioningDto provisioning) {
}
