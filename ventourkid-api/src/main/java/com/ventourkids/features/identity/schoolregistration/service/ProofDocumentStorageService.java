package com.ventourkids.features.identity.schoolregistration.service;

import com.ventourkids.features.identity.entity.DocumentMetadata;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

public interface ProofDocumentStorageService {
    DocumentMetadata uploadDocument(MultipartFile file);
    String generatePresignedGetUrl(UUID documentId);
}
