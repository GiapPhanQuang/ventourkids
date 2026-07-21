package com.ventourkids.management.operationplan.service;

import java.util.UUID;

/**
 * G17 (EDS-002 §6) — mọi checkpoint kind=MEAL đã xác nhận dị ứng thực phẩm cho em CRITICAL.
 * Interface tách khỏi feature y tế/checklist bữa ăn chưa tồn tại — chỉ gọi khi
 * OperationReadyGateProperties.mealAllergyEnabled.
 */
public interface MealAllergyReadyGate {
    boolean isSatisfied(UUID operationPlanId);
}
