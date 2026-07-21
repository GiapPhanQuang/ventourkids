package com.ventourkids.management.operationplan.service;

import java.time.LocalDate;
import java.util.UUID;

/**
 * G16 (EDS-002 §6) — ≥1 bảo hiểm VERIFIED phủ plannedDate + đủ sĩ số. Interface tách khỏi feature
 * bảo hiểm (operation_plan_insurances) chưa tồn tại — validator gọi qua đây để không phụ thuộc code
 * chưa có; test TC-145 mock interface này. Chỉ được gọi khi OperationReadyGateProperties.insuranceEnabled.
 */
public interface InsuranceReadyGate {
    boolean isSatisfied(UUID operationPlanId, LocalDate plannedDate);
}
