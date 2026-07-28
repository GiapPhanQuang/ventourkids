package com.ventourkids.features.booking.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.booking.dto.BookingVersionResponse;
import com.ventourkids.features.booking.dto.CreateProposalRequest;
import com.ventourkids.features.booking.dto.ProposalTemplateResponse;
import com.ventourkids.features.booking.service.BookingVersionService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
public class BookingVersionController {

    private final BookingVersionService bookingVersionService;
    private final BookingActorResolver actorResolver;

    public BookingVersionController(BookingVersionService bookingVersionService, BookingActorResolver actorResolver) {
        this.bookingVersionService = bookingVersionService;
        this.actorResolver = actorResolver;
    }

    @GetMapping("/api/v1/bookings/{bookingId}/versions/active")
    public ResponseEntity<ApiResponse<BookingVersionResponse>> findActiveOrLatest(@PathVariable UUID bookingId,
            Authentication authentication) {
        BookingActor actor = actorResolver.resolve(authentication);
        BookingVersionResponse response = bookingVersionService.findActiveOrLatest(bookingId, actor.profileId(),
                actor.roles());
        return ResponseEntity.ok(ApiResponse.success("Proposal retrieved successfully", response));
    }

    @GetMapping("/api/v1/bookings/{bookingId}/versions")
    public ResponseEntity<ApiResponse<List<BookingVersionResponse>>> findAllVersions(@PathVariable UUID bookingId,
            Authentication authentication) {
        BookingActor actor = actorResolver.resolve(authentication);
        List<BookingVersionResponse> response = bookingVersionService.findAllVersions(bookingId, actor.profileId(),
                actor.roles());
        return ResponseEntity.ok(ApiResponse.success("Proposal versions retrieved successfully", response));
    }

    @GetMapping("/api/v1/bookings/{bookingId}/proposal-template")
    @PreAuthorize("hasAuthority('BOOKING_MANAGE')")
    public ResponseEntity<ApiResponse<ProposalTemplateResponse>> getProposalTemplate(@PathVariable UUID bookingId,
            Authentication authentication) {
        BookingActor actor = actorResolver.resolve(authentication);
        ProposalTemplateResponse response = bookingVersionService.getProposalTemplate(bookingId, actor.profileId());
        return ResponseEntity.ok(ApiResponse.success("Proposal template retrieved successfully", response));
    }

    @PostMapping("/api/v1/bookings/{bookingId}/versions")
    @PreAuthorize("hasAuthority('BOOKING_MANAGE')")
    public ResponseEntity<ApiResponse<BookingVersionResponse>> createProposal(@PathVariable UUID bookingId,
            @Valid @RequestBody CreateProposalRequest req, Authentication authentication) {
        BookingActor actor = actorResolver.resolve(authentication);
        BookingVersionResponse response = bookingVersionService.createProposal(bookingId, req, actor.profileId(),
                actor.accountId());
        return ResponseEntity.status(201).body(ApiResponse.success("Proposal created successfully", response));
    }

    @PatchMapping("/api/v1/booking-versions/{id}/accept")
    @PreAuthorize("hasRole('SCHOOL_REPRESENTATIVE')")
    public ResponseEntity<ApiResponse<BookingVersionResponse>> accept(@PathVariable UUID id,
            Authentication authentication) {
        BookingActor actor = actorResolver.resolve(authentication);
        BookingVersionResponse response = bookingVersionService.accept(id, actor.profileId(), actor.accountId());
        return ResponseEntity.ok(ApiResponse.success("Proposal accepted successfully", response));
    }

    @PatchMapping("/api/v1/booking-versions/{id}/reject")
    @PreAuthorize("hasRole('SCHOOL_REPRESENTATIVE')")
    public ResponseEntity<ApiResponse<BookingVersionResponse>> reject(@PathVariable UUID id,
            @RequestBody RejectRequest req, Authentication authentication) {
        BookingActor actor = actorResolver.resolve(authentication);
        BookingVersionResponse response = bookingVersionService.reject(id, req.reason(), actor.profileId(),
                actor.accountId());
        return ResponseEntity.ok(ApiResponse.success("Proposal rejected successfully", response));
    }

    public record RejectRequest(String reason) {
    }
}
