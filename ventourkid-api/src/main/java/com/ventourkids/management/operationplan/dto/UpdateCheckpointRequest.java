package com.ventourkids.management.operationplan.dto;

import java.time.Instant;

/** Operator tinh chỉnh checkpoint đã seed — thêm toạ độ (G-COORD), sửa giờ dự kiến. Field null = giữ nguyên. */
public class UpdateCheckpointRequest {
    private String name;
    private String description;
    private Instant plannedStart;
    private Instant plannedEnd;
    private Double latitude;
    private Double longitude;
    /** true = xác nhận G17 tại checkpoint MEAL; false = gỡ xác nhận; null = không đổi. */
    private Boolean mealAllergyConfirmed;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Instant getPlannedStart() {
        return plannedStart;
    }

    public void setPlannedStart(Instant plannedStart) {
        this.plannedStart = plannedStart;
    }

    public Instant getPlannedEnd() {
        return plannedEnd;
    }

    public void setPlannedEnd(Instant plannedEnd) {
        this.plannedEnd = plannedEnd;
    }

    public Double getLatitude() {
        return latitude;
    }

    public void setLatitude(Double latitude) {
        this.latitude = latitude;
    }

    public Double getLongitude() {
        return longitude;
    }

    public void setLongitude(Double longitude) {
        this.longitude = longitude;
    }

    public Boolean getMealAllergyConfirmed() {
        return mealAllergyConfirmed;
    }

    public void setMealAllergyConfirmed(Boolean mealAllergyConfirmed) {
        this.mealAllergyConfirmed = mealAllergyConfirmed;
    }
}
