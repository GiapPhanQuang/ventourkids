package com.ventourkids.management.operationplan.service;

import java.time.LocalDate;
import java.util.UUID;

/**
 * G16 (EDS-002 §6) — ≥1 file bảo hiểm đã upload (operation_plans.insurance_documents, jsonb). Interface
 * tách khỏi implementation để validator không phụ thuộc trực tiếp; test TC-145 mock interface này. Chỉ
 * được gọi khi OperationReadyGateProperties.insuranceEnabled.
 */
public interface InsuranceReadyGate {
    boolean isSatisfied(UUID operationPlanId, LocalDate plannedDate);
}
