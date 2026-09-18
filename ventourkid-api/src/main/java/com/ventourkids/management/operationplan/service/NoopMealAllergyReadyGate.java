package com.ventourkids.management.operationplan.service;

import java.util.UUID;

/** Legacy always-pass stub — kept for reference; runtime uses {@link MealAllergyReadyGateImpl}. */
public class NoopMealAllergyReadyGate implements MealAllergyReadyGate {
    @Override
    public boolean isSatisfied(UUID operationPlanId) {
        return true;
    }
}
