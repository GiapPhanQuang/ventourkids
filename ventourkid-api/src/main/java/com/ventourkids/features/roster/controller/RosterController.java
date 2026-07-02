package com.ventourkids.features.roster.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.roster.dto.RosterImportRequest;
import com.ventourkids.features.roster.dto.RosterImportResponse;
import com.ventourkids.features.roster.service.RosterAuthorizationService;
import com.ventourkids.features.roster.service.RosterImportException;
import com.ventourkids.features.roster.service.RosterImportService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * REST API for importing student rosters into a booking.
 */
@RestController
@RequestMapping("/api/v1/bookings/{bookingId}/rosters")
public class RosterController {
    private final RosterImportService rosterImportService;
    private final RosterAuthorizationService authorizationService;

    /**
     * Creates a roster controller.
     *
     * @param rosterImportService roster import service
     * @param authorizationService roster authorization service
     */
    public RosterController(RosterImportService rosterImportService, RosterAuthorizationService authorizationService) {
        this.rosterImportService = rosterImportService;
        this.authorizationService = authorizationService;
    }

    /**
     * Imports a roster file into a booking.
     *
     * @param bookingId    booking identifier
     * @param schoolId     school identifier
     * @param academicYear academic year label
     * @param file         roster file
     * @param authentication current authentication
     * @return import result response
     */
    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<RosterImportResponse>> importRoster(
            @PathVariable UUID bookingId,
            @RequestParam("file") MultipartFile file,
            Authentication authentication) {
        Authentication currentAuthentication = resolveAuthentication(authentication);
        if (currentAuthentication == null || !currentAuthentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ApiResponse<>(
                    false, "Authentication is required", null, Instant.now()));
        }
        if (!authorizationService.canImportRoster(currentAuthentication)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ApiResponse<>(
                    false, "School roster import is not allowed", null, Instant.now()));
        }
        try {
            RosterImportResponse response = rosterImportService.importRoster(new RosterImportRequest(
                    bookingId, actorId(currentAuthentication), authorities(currentAuthentication), file));
            HttpStatus status = response.status().name().equals("SUCCESS") ? HttpStatus.CREATED : HttpStatus.OK;
            return ResponseEntity.status(status).body(ApiResponse.success("Roster import completed", response));
        } catch (RosterImportException exception) {
            return ResponseEntity.status(exception.getStatus()).body(new ApiResponse<>(
                    false, exception.getMessage(), exception.getResponse(), Instant.now()));
        }
    }

    private Authentication resolveAuthentication(Authentication authentication) {
        if (authentication != null) {
            return authentication;
        }
        return SecurityContextHolder.getContext().getAuthentication();
    }

    private UUID actorId(Authentication authentication) {
        try {
            return UUID.fromString(authentication.getName());
        } catch (Exception exception) {
            return null;
        }
    }

    private Set<String> authorities(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .map(authority -> authority.getAuthority())
                .collect(Collectors.toSet());
    }
}
