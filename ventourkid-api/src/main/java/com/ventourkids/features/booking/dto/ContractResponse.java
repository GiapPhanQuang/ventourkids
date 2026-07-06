package com.ventourkids.features.booking.dto;

import com.ventourkids.features.booking.entity.ContractStatus;

import java.time.Instant;
import java.util.UUID;

public record ContractResponse(
        UUID id,
        UUID bookingVersionId,
        UUID bookingId,
        ContractStatus status,
        String content,
        UUID signedDocumentId,
        /** Presigned S3 GET url, regenerated fresh on every read — null until a file is attached.
         * Expires 15 minutes after this response is generated (see AwsS3ContractStorageService). */
        String signedFileUrl,
        String rejectionReason,
        Instant submittedAt,
        Instant reviewedAt,
        Instant createdAt,
        Instant updatedAt) {
}
