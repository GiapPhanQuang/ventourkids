package com.ventourkids.management.operationplan.service;

import com.ventourkids.features.roster.service.RosterStudentMedicalService;
import com.ventourkids.management.operationplan.entity.OperationCheckpoint;
import com.ventourkids.management.operationplan.repository.OperationCheckpointRepository;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * G17: every MEAL checkpoint must be allergy-confirmed. When CRITICAL food-allergy students exist,
 * at least one MEAL stop is required and all MEAL stops must be confirmed.
 */
@Component
public class MealAllergyReadyGateImpl implements MealAllergyReadyGate {
    private final OperationCheckpointRepository checkpointRepository;
    private final RosterStudentMedicalService medicalService;

    public MealAllergyReadyGateImpl(
            OperationCheckpointRepository checkpointRepository,
            RosterStudentMedicalService medicalService) {
        this.checkpointRepository = checkpointRepository;
        this.medicalService = medicalService;
    }

    @Override
    public boolean isSatisfied(UUID operationPlanId) {
        List<OperationCheckpoint> mealStops = checkpointRepository
                .findByOperationPlanIdOrderBySortOrderAsc(operationPlanId)
                .stream()
                .filter(cp -> "MEAL".equalsIgnoreCase(cp.getKind()))
                .toList();
        long criticalFoodAllergy = medicalService.countCriticalWithFoodAllergy(operationPlanId);
        if (mealStops.isEmpty()) {
            // No meal stops: only block when CRITICAL food-allergy students exist (need a MEAL to confirm).
            return criticalFoodAllergy == 0;
        }
        return mealStops.stream().allMatch(cp -> cp.getMealAllergyConfirmedAt() != null);
    }
}
