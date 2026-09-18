package com.ventourkids.features.incident.service;

import com.ventourkids.features.incident.dto.AttachEvidenceRequest;
import com.ventourkids.features.incident.dto.IncidentEvidenceResponse;
import com.ventourkids.features.incident.entity.IncidentEvidenceItem;
import com.ventourkids.features.media.service.MediaStorageService;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

/**
 * Helpers for {@code incident_reports.evidences} jsonb (append-only, BR-59).
 */
public final class IncidentEvidenceSupport {

    private IncidentEvidenceSupport() {
    }

    public static List<IncidentEvidenceItem> emptyList() {
        return new ArrayList<>();
    }

    public static List<IncidentEvidenceItem> ensureMutable(List<IncidentEvidenceItem> evidences) {
        return evidences == null ? emptyList() : new ArrayList<>(evidences);
    }

    public static IncidentEvidenceItem fromRequest(AttachEvidenceRequest req, UUID uploadedBy) {
        IncidentEvidenceItem item = new IncidentEvidenceItem();
        item.setId(UUID.randomUUID());
        item.setEvidenceType(req.getEvidenceType());
        item.setFileUrl(req.getFileUrl());
        item.setNoteContent(req.getNoteContent());
        item.setDescription(req.getDescription());
        item.setUploadedBy(uploadedBy);
        item.setUploadedAt(Instant.now());
        item.setDocumentMetadataId(req.getDocumentMetadataId());
        return item;
    }

    public static List<IncidentEvidenceItem> fromRequests(List<AttachEvidenceRequest> requests, UUID uploadedBy) {
        if (requests == null || requests.isEmpty()) {
            return emptyList();
        }
        return requests.stream().map(req -> fromRequest(req, uploadedBy)).toList();
    }

    public static List<IncidentEvidenceResponse> toResponses(UUID incidentId, List<IncidentEvidenceItem> evidences) {
        return toResponses(incidentId, evidences, IncidentEvidenceItem::getFileUrl);
    }

    public static List<IncidentEvidenceResponse> toResponses(
            UUID incidentId,
            List<IncidentEvidenceItem> evidences,
            Function<IncidentEvidenceItem, String> fileUrlResolver) {
        return ensureMutable(evidences).stream()
                .sorted(Comparator.comparing(IncidentEvidenceItem::getUploadedAt,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .map(item -> new IncidentEvidenceResponse(
                        item.getId(),
                        incidentId,
                        item.getEvidenceType(),
                        fileUrlResolver.apply(item),
                        item.getNoteContent(),
                        item.getDescription(),
                        item.getUploadedBy(),
                        item.getUploadedAt()))
                .toList();
    }

    /**
     * Prefer a fresh presigned URL from storage metadata; fall back to the URL stored on the item.
     */
    public static String resolveFileUrl(IncidentEvidenceItem item, MediaStorageService mediaStorageService) {
        if (item.getDocumentMetadataId() != null && mediaStorageService != null) {
            try {
                return mediaStorageService.generatePresignedGetUrl(item.getDocumentMetadataId());
            } catch (IllegalArgumentException ignored) {
                // Metadata may be missing for legacy rows — use persisted fileUrl instead.
            }
        }
        return item.getFileUrl();
    }
}
