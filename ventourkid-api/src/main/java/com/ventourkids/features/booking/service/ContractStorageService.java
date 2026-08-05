package com.ventourkids.features.booking.service;

import com.ventourkids.features.identity.entity.DocumentMetadata;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

/** BR-61 — signed contract files must be stored in external storage (S3), never in the DB. */
public interface ContractStorageService {
    DocumentMetadata uploadSignedContract(MultipartFile file);

    String generatePresignedGetUrl(UUID documentId);

    /** Download signed PDF bytes for OCR / amount extraction. */
    byte[] download(UUID documentId);
}
