package com.ventourkids.management.operationplan.service;

import com.ventourkids.management.operationplan.dto.InsuranceDocumentResponse;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

/**
 * Bảo hiểm du lịch cho operation plan (G16, EDS-002 §6 — V57, 2026-07-24). Chỉ là danh sách file
 * scan/PDF đính kèm (giống cơ chế signed-file của Contract), lưu trong {@code operation_plans.
 * insurance_documents} (jsonb) — không có bảng/entity riêng. Operator tự nhập sau khi roster đã chốt
 * (FE chỉ hiện tab này khi {@code plan.rosterLockedAt != null}); backend không ép buộc thêm điều kiện.
 */
public interface OperationPlanInsuranceService {
    List<InsuranceDocumentResponse> findByPlan(UUID planId);

    InsuranceDocumentResponse upload(UUID planId, MultipartFile file, UUID actorAccountId);

    void delete(UUID planId, UUID insuranceDocumentId);
}
