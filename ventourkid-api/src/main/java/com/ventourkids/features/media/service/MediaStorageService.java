package com.ventourkids.features.media.service;

import com.ventourkids.features.identity.entity.DocumentMetadata;

public interface MediaStorageService {
    DocumentMetadata uploadTourMedia(byte[] bytes, String originalFilename, String contentType, java.util.UUID tourId);

    DocumentMetadata uploadTourPackageImage(
            byte[] bytes,
            String originalFilename,
            String contentType,
            java.util.UUID tourPackageId);

    byte[] download(java.util.UUID documentMetadataId);

    String generatePresignedGetUrl(java.util.UUID documentMetadataId);

    /** Hard-delete the S3 object and {@code document_metadata} row when present. */
    void delete(java.util.UUID documentMetadataId);
}
