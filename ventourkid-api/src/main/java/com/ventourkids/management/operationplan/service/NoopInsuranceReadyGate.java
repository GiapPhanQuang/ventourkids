package com.ventourkids.management.operationplan.service;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Superseded by {@link OperationPlanInsuranceReadyGateImpl} (V57, 2026-07-24) — bảo hiểm giờ là
 * jsonb trên operation_plans (insurance_documents), không còn cần bean Noop giữ chỗ nữa. Không xoá
 * class (còn tham chiếu trong lịch sử/có thể tái dùng cho gate khác cần "luôn pass" tạm thời) — chỉ
 * bỏ {@code @Component} để tránh 2 bean cùng implement InsuranceReadyGate.
 */
public class NoopInsuranceReadyGate implements InsuranceReadyGate {
    @Override
    public boolean isSatisfied(UUID operationPlanId, LocalDate plannedDate) {
        return true;
    }
}
