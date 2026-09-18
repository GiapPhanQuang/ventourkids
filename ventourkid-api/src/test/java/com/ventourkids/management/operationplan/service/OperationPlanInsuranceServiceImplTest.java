package com.ventourkids.management.operationplan.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.entity.DocumentMetadata;
import com.ventourkids.management.operationplan.dto.InsuranceDocumentResponse;
import com.ventourkids.management.operationplan.entity.InsuranceDocument;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OperationPlanInsuranceServiceImplTest {

    @Mock
    private OperationPlanRepository planRepository;
    @Mock
    private OperationPlanDocumentStorageService storageService;

    private OperationPlanInsuranceService service;

    @BeforeEach
    void setUp() {
        service = new OperationPlanInsuranceServiceImpl(planRepository, storageService);
    }

    private OperationPlan planWithId(UUID id) {
        OperationPlan plan = new OperationPlan();
        plan.setId(id);
        return plan;
    }

    @Test
    void upload_whenPlanExists_storesDocumentReferenceOnPlan() {
        UUID planId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        OperationPlan plan = planWithId(planId);
        when(planRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(planRepository.save(any(OperationPlan.class))).thenAnswer(inv -> inv.getArgument(0));

        DocumentMetadata metadata = new DocumentMetadata();
        metadata.setId(UUID.randomUUID());
        metadata.setOriginalFilename("bao-hiem.pdf");
        when(storageService.uploadDocument(any())).thenReturn(metadata);
        when(storageService.generatePresignedGetUrl(metadata.getId())).thenReturn("https://s3.example/presigned");

        MockMultipartFile file = new MockMultipartFile("file", "bao-hiem.pdf", "application/pdf", new byte[] { 1 });
        InsuranceDocumentResponse response = service.upload(planId, file, actorId);

        assertThat(response.originalFilename()).isEqualTo("bao-hiem.pdf");
        assertThat(response.url()).isEqualTo("https://s3.example/presigned");
        assertThat(response.uploadedByAccountId()).isEqualTo(actorId);
        assertThat(response.status()).isEqualTo(com.ventourkids.management.operationplan.entity.InsuranceStatus.PENDING);
        assertThat(plan.getInsuranceDocuments()).hasSize(1);
        assertThat(plan.getInsuranceDocuments().get(0).getDocumentId()).isEqualTo(metadata.getId());
    }

    @Test
    void verify_marksDocumentVerified() {
        UUID planId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        OperationPlan plan = planWithId(planId);
        InsuranceDocument doc = new InsuranceDocument();
        doc.setId(UUID.randomUUID());
        doc.setStatus(com.ventourkids.management.operationplan.entity.InsuranceStatus.PENDING);
        plan.getInsuranceDocuments().add(doc);
        when(planRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(planRepository.save(any(OperationPlan.class))).thenAnswer(inv -> inv.getArgument(0));

        InsuranceDocumentResponse response = service.verify(planId, doc.getId(), actorId);

        assertThat(response.status()).isEqualTo(com.ventourkids.management.operationplan.entity.InsuranceStatus.VERIFIED);
        assertThat(response.verifiedByAccountId()).isEqualTo(actorId);
        assertThat(doc.getStatus()).isEqualTo(com.ventourkids.management.operationplan.entity.InsuranceStatus.VERIFIED);
    }

    @Test
    void upload_whenPlanMissing_throwsNotFoundAndNeverUploads() {
        UUID planId = UUID.randomUUID();
        when(planRepository.findById(planId)).thenReturn(Optional.empty());

        MockMultipartFile file = new MockMultipartFile("file", "bao-hiem.pdf", "application/pdf", new byte[] { 1 });

        assertThatThrownBy(() -> service.upload(planId, file, UUID.randomUUID()))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("code", "OPPLAN_NOT_FOUND");
    }

    @Test
    void findByPlan_returnsDocumentsWithPresignedUrls() {
        UUID planId = UUID.randomUUID();
        OperationPlan plan = planWithId(planId);
        InsuranceDocument doc = new InsuranceDocument();
        doc.setId(UUID.randomUUID());
        doc.setDocumentId(UUID.randomUUID());
        doc.setOriginalFilename("bao-viet.pdf");
        doc.setUploadedAt(Instant.now());
        plan.getInsuranceDocuments().add(doc);
        when(planRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(storageService.generatePresignedGetUrl(doc.getDocumentId())).thenReturn("https://s3.example/presigned");

        List<InsuranceDocumentResponse> result = service.findByPlan(planId);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).url()).isEqualTo("https://s3.example/presigned");
    }

    @Test
    void delete_whenDocumentExists_removesFromPlan() {
        UUID planId = UUID.randomUUID();
        OperationPlan plan = planWithId(planId);
        InsuranceDocument doc = new InsuranceDocument();
        doc.setId(UUID.randomUUID());
        plan.getInsuranceDocuments().add(doc);
        when(planRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(planRepository.save(any(OperationPlan.class))).thenAnswer(inv -> inv.getArgument(0));

        service.delete(planId, doc.getId());

        assertThat(plan.getInsuranceDocuments()).isEmpty();
    }

    @Test
    void delete_whenDocumentMissing_throwsNotFound() {
        UUID planId = UUID.randomUUID();
        OperationPlan plan = planWithId(planId);
        when(planRepository.findById(planId)).thenReturn(Optional.of(plan));

        assertThatThrownBy(() -> service.delete(planId, UUID.randomUUID()))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("code", "OPPLAN_INSURANCE_NOT_FOUND");
    }
}
