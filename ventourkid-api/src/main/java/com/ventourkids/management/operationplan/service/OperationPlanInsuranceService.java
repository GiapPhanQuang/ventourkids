package com.ventourkids.management.operationplan.service;

import com.ventourkids.management.operationplan.dto.InsuranceDocumentResponse;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

/**
 * Tour insurance files for an operation plan (G16). Upload → PENDING; TM verify → VERIFIED.
 */
public interface OperationPlanInsuranceService {
    List<InsuranceDocumentResponse> findByPlan(UUID planId);

    InsuranceDocumentResponse upload(UUID planId, MultipartFile file, UUID actorAccountId);

    InsuranceDocumentResponse verify(UUID planId, UUID insuranceDocumentId, UUID actorAccountId);

    void delete(UUID planId, UUID insuranceDocumentId);
}
