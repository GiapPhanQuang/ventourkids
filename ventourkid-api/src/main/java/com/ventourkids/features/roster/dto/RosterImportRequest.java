package com.ventourkids.features.roster.dto;

import org.springframework.web.multipart.MultipartFile;

import java.util.Set;
import java.util.UUID;

/**
 * Command object passed from the controller to the roster import service.
 *
 * @param bookingId        booking identifier receiving the roster
 * @param schoolId         owning school identifier
 * @param academicYear     academic year used for class membership
 * @param uploadedByUserId account identifier of the uploader when available
 * @param file             uploaded roster spreadsheet
 */
public record RosterImportRequest(
        UUID bookingId,
        UUID uploadedByUserId,
        Set<String> authorities,
        MultipartFile file,
        RosterReImportMode reImportMode) {
    public RosterImportRequest {
        if (authorities == null) {
            authorities = Set.of();
        }
        if (reImportMode == null) {
            reImportMode = RosterReImportMode.SKIP_EXISTING;
        }
    }

    public RosterImportRequest(UUID bookingId, UUID uploadedByUserId, Set<String> authorities, MultipartFile file) {
        this(bookingId, uploadedByUserId, authorities, file, RosterReImportMode.SKIP_EXISTING);
    }

    public RosterImportRequest(UUID bookingId, UUID uploadedByUserId, MultipartFile file) {
        this(bookingId, uploadedByUserId, Set.of(), file, RosterReImportMode.SKIP_EXISTING);
    }
}
