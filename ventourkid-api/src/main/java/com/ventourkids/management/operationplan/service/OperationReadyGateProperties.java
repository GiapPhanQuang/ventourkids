package com.ventourkids.management.operationplan.service;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Feature flags for optional READY gates (EDS-002 §6). Defaults align with
 * {@code application.yml}: insurance off until set, meal allergy on, coordinates on.
 * Disabled gates are treated as passed — do not remove gate code.
 */
@Component
@ConfigurationProperties(prefix = "app.operation-plan.ready-gates")
public class OperationReadyGateProperties {
    private boolean insuranceEnabled = false;
    private boolean mealAllergyEnabled = true;
    private boolean coordinateEnabled = true;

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
