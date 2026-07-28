package com.ventourkids.management.operationplan.service;

import com.ventourkids.management.operationplan.entity.InsuranceDocument;
import com.ventourkids.management.operationplan.entity.InsuranceStatus;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OperationPlanInsuranceReadyGateImplTest {

    @Mock
    private OperationPlanRepository planRepository;

    private OperationPlanInsuranceReadyGateImpl gate;

    @Test
    void isSatisfied_whenPendingOnly_returnsFalse() {
        gate = new OperationPlanInsuranceReadyGateImpl(planRepository);
        UUID planId = UUID.randomUUID();
        OperationPlan plan = new OperationPlan();
        plan.setId(planId);
        InsuranceDocument doc = new InsuranceDocument();
        doc.setStatus(InsuranceStatus.PENDING);
        plan.getInsuranceDocuments().add(doc);
        when(planRepository.findById(planId)).thenReturn(Optional.of(plan));

        assertThat(gate.isSatisfied(planId, LocalDate.of(2026, 8, 15))).isFalse();
    }

    @Test
    void isSatisfied_whenAtLeastOneVerified_returnsTrue() {
        gate = new OperationPlanInsuranceReadyGateImpl(planRepository);
        UUID planId = UUID.randomUUID();
        OperationPlan plan = new OperationPlan();
        plan.setId(planId);
        InsuranceDocument doc = new InsuranceDocument();
        doc.setStatus(InsuranceStatus.VERIFIED);
        plan.getInsuranceDocuments().add(doc);
        when(planRepository.findById(planId)).thenReturn(Optional.of(plan));

        assertThat(gate.isSatisfied(planId, LocalDate.of(2026, 8, 15))).isTrue();
    }

    @Test
    void isSatisfied_whenNoDocumentsUploaded_returnsFalse() {
        gate = new OperationPlanInsuranceReadyGateImpl(planRepository);
        UUID planId = UUID.randomUUID();
        OperationPlan plan = new OperationPlan();
        plan.setId(planId);
        when(planRepository.findById(planId)).thenReturn(Optional.of(plan));

        assertThat(gate.isSatisfied(planId, LocalDate.of(2026, 8, 15))).isFalse();
    }

    @Test
    void isSatisfied_whenPlanMissing_returnsFalse() {
        gate = new OperationPlanInsuranceReadyGateImpl(planRepository);
        UUID planId = UUID.randomUUID();
        when(planRepository.findById(planId)).thenReturn(Optional.empty());

        assertThat(gate.isSatisfied(planId, LocalDate.of(2026, 8, 15))).isFalse();
    }
}
