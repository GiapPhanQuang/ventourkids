package com.ventourkids.management.operationplan.service;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Feature flags cho các gate READY phụ thuộc feature khác chưa xong (EDS-002 §6 note — "validator
 * gọi gate qua interface, MVP có thể feature-flag tắt tạm... KHÔNG xóa gate"). Mặc định TẮT cả 3 vì
 * bảo hiểm/y tế/Map4D-toạ-độ-checkpoint chưa có luồng end-to-end — bật lại từng cái khi feature đó
 * xong, không cần sửa code validator.
 */
@Component
@ConfigurationProperties(prefix = "app.operation-plan.ready-gates")
public class OperationReadyGateProperties {
    private boolean insuranceEnabled = false;
    private boolean mealAllergyEnabled = false;
    private boolean coordinateEnabled = false;

    public boolean isInsuranceEnabled() {
        return insuranceEnabled;
    }

    public void setInsuranceEnabled(boolean insuranceEnabled) {
        this.insuranceEnabled = insuranceEnabled;
    }

    public boolean isMealAllergyEnabled() {
        return mealAllergyEnabled;
    }

    public void setMealAllergyEnabled(boolean mealAllergyEnabled) {
        this.mealAllergyEnabled = mealAllergyEnabled;
    }

    public boolean isCoordinateEnabled() {
        return coordinateEnabled;
    }

    public void setCoordinateEnabled(boolean coordinateEnabled) {
        this.coordinateEnabled = coordinateEnabled;
    }
}
