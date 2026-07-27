package com.ventourkids.management.operationplan.service;

import com.ventourkids.management.operationplan.entity.OperationCheckpoint;
import com.ventourkids.management.operationplan.repository.OperationCheckpointRepository;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * G17 thật: mọi checkpoint kind=MEAL phải có mealAllergyConfirmedAt.
 * Không có MEAL → pass (không có bữa ăn cần xác nhận).
 */
@Component
public class MealAllergyReadyGateImpl implements MealAllergyReadyGate {
    private final OperationCheckpointRepository checkpointRepository;

    public MealAllergyReadyGateImpl(OperationCheckpointRepository checkpointRepository) {
        this.checkpointRepository = checkpointRepository;
    }

    @Override
    public boolean isSatisfied(UUID operationPlanId) {
        List<OperationCheckpoint> mealStops = checkpointRepository
                .findByOperationPlanIdOrderBySortOrderAsc(operationPlanId)
                .stream()
                .filter(cp -> "MEAL".equalsIgnoreCase(cp.getKind()))
                .toList();
        if (mealStops.isEmpty()) {
            return true;
        }
        return mealStops.stream().allMatch(cp -> cp.getMealAllergyConfirmedAt() != null);
    }
}
