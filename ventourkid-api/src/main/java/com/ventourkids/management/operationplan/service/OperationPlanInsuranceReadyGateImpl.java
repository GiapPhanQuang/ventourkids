package com.ventourkids.management.operationplan.service;

import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.UUID;

/**
 * G16 thật (thay NoopInsuranceReadyGate) — ≥1 file bảo hiểm đã upload (V57, 2026-07-24: đơn giản
 * hoá, không còn theo dõi ngày hiệu lực/sĩ số, chỉ là file đính kèm). Chỉ được gọi khi
 * OperationReadyGateProperties.insuranceEnabled=true (mặc định vẫn false).
 */
@Component
public class OperationPlanInsuranceReadyGateImpl implements InsuranceReadyGate {

    private final OperationPlanRepository planRepository;

    public OperationPlanInsuranceReadyGateImpl(OperationPlanRepository planRepository) {
        this.planRepository = planRepository;
    }

    @Override
    public boolean isSatisfied(UUID operationPlanId, LocalDate plannedDate) {
        return planRepository.findById(operationPlanId)
                .map(plan -> !plan.getInsuranceDocuments().isEmpty())
                .orElse(false);
    }
}
