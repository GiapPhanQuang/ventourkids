package com.ventourkids.features.media.service;

import com.ventourkids.features.identity.entity.DocumentMetadata;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

public interface MediaStorageService {
    DocumentMetadata uploadTourMedia(byte[] bytes, String originalFilename, String contentType, UUID tourId);

    DocumentMetadata uploadTourPackageImage(
            byte[] bytes,
            String originalFilename,
            String contentType,
            UUID tourPackageId);

    byte[] download(UUID documentMetadataId);

    String generatePresignedGetUrl(UUID documentMetadataId);

    default Map<UUID, String> generatePresignedGetUrls(Collection<UUID> documentMetadataIds) {
        return documentMetadataIds.stream()
                .distinct()
                .collect(Collectors.toMap(Function.identity(), this::generatePresignedGetUrl));
    }

    /** Hard-delete the S3 object and {@code document_metadata} row when present. */
    void delete(UUID documentMetadataId);

    /**
     * Gắn metadata cho object S3 đã tồn tại (ví dụ bản ghi livestream) mà không upload lại.
     */
    DocumentMetadata registerExistingObject(
            String objectKey,
            String originalFilename,
            String mimeType,
            long sizeBytes);
}
