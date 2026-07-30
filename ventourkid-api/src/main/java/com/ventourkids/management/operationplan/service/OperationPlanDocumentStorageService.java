package com.ventourkids.management.operationplan.service;

import com.ventourkids.features.identity.entity.DocumentMetadata;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

/** Mirrors ContractStorageService/ProofDocumentStorageService for operation-plan attachments (insurance scans). */
public interface OperationPlanDocumentStorageService {
    DocumentMetadata uploadDocument(MultipartFile file);

    String generatePresignedGetUrl(UUID documentId);
}
