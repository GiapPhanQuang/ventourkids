package com.ventourkids.management.operationplan.service;

import org.springframework.stereotype.Component;

import java.util.UUID;

/** Default bean until the medical/meal-checklist feature exists — always satisfied. See NoopInsuranceReadyGate. */
@Component
public class NoopMealAllergyReadyGate implements MealAllergyReadyGate {
    @Override
    public boolean isSatisfied(UUID operationPlanId) {
        return true;
    }
}
