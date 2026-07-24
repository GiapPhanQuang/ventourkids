package com.ventourkids.management.tourguide.dto;

import jakarta.validation.constraints.Size;

/** Chỉ sửa được licenseUrl — guideCode/account bất biến. */
public class UpdateTourGuideRequest {
    @Size(max = 500)
    private String licenseUrl;

    public String getLicenseUrl() {
        return licenseUrl;
    }

    public void setLicenseUrl(String licenseUrl) {
        this.licenseUrl = licenseUrl;
    }
}
