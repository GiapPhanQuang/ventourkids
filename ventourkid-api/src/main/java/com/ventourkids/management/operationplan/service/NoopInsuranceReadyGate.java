package com.ventourkids.management.operationplan.service;

import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Default bean until the Assurance/insurance feature exists — always satisfied. Irrelevant while
 * {@code OperationReadyGateProperties.insuranceEnabled=false} (validator skips calling it), kept as
 * a safe default for when someone flips the flag before a real implementation replaces this bean.
 */
@Component
public class NoopInsuranceReadyGate implements InsuranceReadyGate {
    @Override
    public boolean isSatisfied(UUID operationPlanId, LocalDate plannedDate) {
        return true;
    }
}
