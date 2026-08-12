package com.ventourkids.management.operationplan.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.entity.DocumentMetadata;
import com.ventourkids.management.operationplan.dto.InsuranceDocumentResponse;
import com.ventourkids.management.operationplan.entity.InsuranceDocument;
import com.ventourkids.management.operationplan.entity.InsuranceStatus;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
public class OperationPlanInsuranceServiceImpl implements OperationPlanInsuranceService {

    private final OperationPlanRepository planRepository;
    private final OperationPlanDocumentStorageService storageService;

    public OperationPlanInsuranceServiceImpl(
            OperationPlanRepository planRepository,
            OperationPlanDocumentStorageService storageService) {
        this.planRepository = planRepository;
        this.storageService = storageService;
    }

    @Override
    @Transactional(readOnly = true)
    public List<InsuranceDocumentResponse> findByPlan(UUID planId) {
        return getPlanOrThrow(planId).getInsuranceDocuments().stream()
                .sorted(Comparator.comparing(InsuranceDocument::getUploadedAt,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public InsuranceDocumentResponse upload(UUID planId, MultipartFile file, UUID actorAccountId) {
        OperationPlan plan = getPlanOrThrow(planId);

        DocumentMetadata fileMetadata = storageService.uploadDocument(file);
        InsuranceDocument document = new InsuranceDocument();
        document.setId(UUID.randomUUID());
        document.setDocumentId(fileMetadata.getId());
        document.setOriginalFilename(fileMetadata.getOriginalFilename());
        document.setUploadedAt(Instant.now());
        document.setUploadedByAccountId(actorAccountId);
        document.setStatus(InsuranceStatus.PENDING);

        plan.getInsuranceDocuments().add(document);
        planRepository.save(plan);
        return toResponse(document);
    }

    @Override
    @Transactional
    public InsuranceDocumentResponse verify(UUID planId, UUID insuranceDocumentId, UUID actorAccountId) {
        OperationPlan plan = getPlanOrThrow(planId);
        InsuranceDocument document = findDocumentOrThrow(plan, insuranceDocumentId);
        if (document.getStatus() == InsuranceStatus.VERIFIED) {
            return toResponse(document);
        }

        document.setStatus(InsuranceStatus.VERIFIED);
        document.setVerifiedAt(Instant.now());
        document.setVerifiedByAccountId(actorAccountId);
        planRepository.save(plan);
        return toResponse(document);
    }

    @Override
    @Transactional
    public void delete(UUID planId, UUID insuranceDocumentId) {
        OperationPlan plan = getPlanOrThrow(planId);
        boolean removed = plan.getInsuranceDocuments().removeIf(d -> insuranceDocumentId.equals(d.getId()));
        if (!removed) {
            throw new AppException("OPPLAN_INSURANCE_NOT_FOUND", "Insurance document not found",
                    HttpStatus.NOT_FOUND);
        }
        planRepository.save(plan);
    }

    private InsuranceDocument findDocumentOrThrow(OperationPlan plan, UUID insuranceDocumentId) {
        return plan.getInsuranceDocuments().stream()
                .filter(d -> insuranceDocumentId.equals(d.getId()))
                .findFirst()
                .orElseThrow(() -> new AppException("OPPLAN_INSURANCE_NOT_FOUND",
                        "Insurance document not found", HttpStatus.NOT_FOUND));
    }

    private OperationPlan getPlanOrThrow(UUID planId) {
        return planRepository.findById(planId)
                .orElseThrow(() -> new AppException("OPPLAN_NOT_FOUND", "Operation plan not found",
                        HttpStatus.NOT_FOUND));
    }

    private InsuranceDocumentResponse toResponse(InsuranceDocument document) {
        String url = document.getDocumentId() == null
                ? null
                : storageService.generatePresignedGetUrl(document.getDocumentId());
        return new InsuranceDocumentResponse(
                document.getId(),
                document.getOriginalFilename(),
                url,
                document.getInsurerName(),
                document.getPolicyNumber(),
                document.getEffectiveFrom(),
                document.getEffectiveTo(),
                document.getCoveredParticipantCount(),
                document.getCoverageAmountPerPerson(),
                document.getPremiumFee(),
                document.getUploadedAt(),
                document.getUploadedByAccountId(),
                document.getStatus(),
                document.getVerifiedAt(),
                document.getVerifiedByAccountId());
    }
}
