package com.ventourkids.features.booking.dto;

import com.ventourkids.features.booking.entity.ContractClauseSnapshot;
import com.ventourkids.features.booking.entity.ContractStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ContractResponse(
        UUID id,
        UUID bookingVersionId,
        UUID bookingId,
        ContractStatus status,
        String content,
        /** Version của template lúc sinh hợp đồng — null với hợp đồng tự soạn/legacy. */
        Integer templateVersion,
        /** Snapshot điều khoản (body còn nguyên placeholder) — null với hợp đồng tự soạn/legacy. */
        List<ContractClauseSnapshot> clauses,
        /** Index các điều khoản lệch so với template (màn TM highlight); -1 = lệch cấu trúc/toàn bộ. */
        List<Integer> deviatedClauseIndexes,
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
