package com.ventourkids.features.roster.dto;

import java.util.UUID;

/**
 * Thêm 1 HDV vào plan hiện tại (GuideAssignmentTab) — EITHER chọn 1 HDV có sẵn trong danh mục
 * (registryGuideId), OR khai tên+SĐT cho 1 HDV mới (fullName/phone) — backend tự tra: khớp SĐT với
 * HDV có sẵn thì liên kết, không khớp thì tự tạo Account+profile mới (2026-07-24).
 */
public class AddPlanGuideRequest {
    private UUID registryGuideId;

    private String fullName;

    private String phone;

    /** Số thẻ HDV thật nếu đã biết ngay lúc thêm mới — chỉ dùng khi tạo mới, bỏ qua nếu liên kết HDV có sẵn. */
    private String guideCode;

    public UUID getRegistryGuideId() {
        return registryGuideId;
    }

    public void setRegistryGuideId(UUID registryGuideId) {
        this.registryGuideId = registryGuideId;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getGuideCode() {
        return guideCode;
    }

    public void setGuideCode(String guideCode) {
        this.guideCode = guideCode;
    }
}
