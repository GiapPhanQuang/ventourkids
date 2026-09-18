package com.ventourkids.management.tourguide.dto;

import jakarta.validation.constraints.Size;

import java.util.Map;

/**
 * Sửa được guideCode + licenseUrl + attrs — account bất biến. guideCode/attrs=null nghĩa là giữ
 * nguyên (2026-07-24: guideCode ban đầu tự sinh TG-%04d để không bao giờ trống, nhưng operator có
 * thể ghi đè bằng số thẻ HDV thật khi đã biết — uniqueness vẫn được service kiểm tra).
 */
public class UpdateTourGuideRequest {
    @Size(max = 20)
    private String guideCode;

    @Size(max = 500)
    private String licenseUrl;

    private Map<String, Object> attrs;

    public String getGuideCode() {
        return guideCode;
    }

    public void setGuideCode(String guideCode) {
        this.guideCode = guideCode;
    }

    public String getLicenseUrl() {
        return licenseUrl;
    }

    public void setLicenseUrl(String licenseUrl) {
        this.licenseUrl = licenseUrl;
    }

    public Map<String, Object> getAttrs() {
        return attrs;
    }

    public void setAttrs(Map<String, Object> attrs) {
        this.attrs = attrs;
    }
}
