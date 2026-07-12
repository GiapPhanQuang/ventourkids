package com.ventourkids.features.media.service;

import com.ventourkids.features.identity.entity.DocumentMetadata;

public interface MediaStorageService {
    DocumentMetadata uploadTourMedia(byte[] bytes, String originalFilename, String contentType, java.util.UUID tourId);

    byte[] download(java.util.UUID documentMetadataId);

    String generatePresignedGetUrl(java.util.UUID documentMetadataId);
}
