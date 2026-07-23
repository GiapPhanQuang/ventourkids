package com.ventourkids.features.roster.dto;

import org.springframework.web.multipart.MultipartFile;

import java.util.Set;
import java.util.UUID;

/**
 * Command object passed from the controller to the roster import service.
 */
public record RosterImportRequest(
        UUID bookingId,
        UUID uploadedByUserId,
        Set<String> authorities,
        MultipartFile file,
        RosterReImportMode reImportMode,
        RosterImportScope importScope) {
    public RosterImportRequest {
        if (authorities == null) {
            authorities = Set.of();
        }
        if (reImportMode == null) {
            reImportMode = RosterReImportMode.SKIP_EXISTING;
        }
        if (importScope == null) {
            importScope = RosterImportScope.STUDENTS;
        }
    }

    public RosterImportRequest(UUID bookingId, UUID uploadedByUserId, Set<String> authorities, MultipartFile file,
                               RosterReImportMode reImportMode) {
        this(bookingId, uploadedByUserId, authorities, file, reImportMode, RosterImportScope.STUDENTS);
    }

    public RosterImportRequest(UUID bookingId, UUID uploadedByUserId, Set<String> authorities, MultipartFile file) {
        this(bookingId, uploadedByUserId, authorities, file, RosterReImportMode.SKIP_EXISTING, RosterImportScope.STUDENTS);
    }

    public RosterImportRequest(UUID bookingId, UUID uploadedByUserId, MultipartFile file) {
        this(bookingId, uploadedByUserId, Set.of(), file, RosterReImportMode.SKIP_EXISTING, RosterImportScope.STUDENTS);
    }
}
