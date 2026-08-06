package com.ventourkids.management.operationplan.service;

import com.ventourkids.management.operationplan.entity.InsuranceStatus;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.UUID;

/** G16: ≥1 VERIFIED group insurance scan on the operation plan. */
@Component
public class OperationPlanInsuranceReadyGateImpl implements InsuranceReadyGate {

    private final OperationPlanRepository planRepository;

    public OperationPlanInsuranceReadyGateImpl(OperationPlanRepository planRepository) {
        this.planRepository = planRepository;
    }

    @Override
    public boolean isSatisfied(UUID operationPlanId, LocalDate plannedDate) {
        return planRepository.findById(operationPlanId)
                .map(plan -> plan.getInsuranceDocuments().stream()
                        .anyMatch(doc -> doc.getStatus() == InsuranceStatus.VERIFIED))
                .orElse(false);
    }
}
