package com.ventourkids.features.booking.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.booking.dto.AssignBookingRequest;
import com.ventourkids.features.booking.dto.BookingResponse;
import com.ventourkids.features.booking.dto.BookingCancellationRequest;
import com.ventourkids.features.booking.dto.BookingStatusHistoryResponse;
import com.ventourkids.features.booking.dto.BookingTransferHistoryResponse;
import com.ventourkids.features.booking.dto.CreateBookingRequest;
import com.ventourkids.features.booking.dto.DeclineBookingRequest;
import com.ventourkids.features.booking.dto.ReassignBookingRequest;
import com.ventourkids.features.booking.dto.SalesStaffOptionResponse;
import com.ventourkids.features.booking.service.BookingService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/bookings")
public class BookingController {

    private final BookingService bookingService;
    private final BookingActorResolver actorResolver;

    public BookingController(BookingService bookingService, BookingActorResolver actorResolver) {
        this.bookingService = bookingService;
        this.actorResolver = actorResolver;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('BOOKING_MANAGE') or hasAuthority('TOUR_REQUEST_CREATE')")
    public ResponseEntity<ApiResponse<BookingResponse>> create(@Valid @RequestBody CreateBookingRequest req,
            Authentication authentication) {
        BookingActor actor = actorResolver.resolve(authentication);
        BookingResponse response = bookingService.create(req, actor.profileId(), actor.primaryBookingRole(),
                actor.accountId());
        return ResponseEntity.status(201).body(ApiResponse.success("Booking created successfully", response));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<BookingResponse>>> findAll(Authentication authentication) {
        BookingActor actor = actorResolver.resolve(authentication);
        List<BookingResponse> response = bookingService.findAll(actor.profileId(), actor.roles());
        return ResponseEntity.ok(ApiResponse.success("Bookings retrieved successfully", response));
    }

    @GetMapping("/assignable-sales")
    @PreAuthorize("hasAuthority('BOOKING_MANAGE')")
    public ResponseEntity<ApiResponse<List<SalesStaffOptionResponse>>> listAssignableSales(
            Authentication authentication) {
        BookingActor actor = actorResolver.resolve(authentication);
        List<SalesStaffOptionResponse> response = bookingService.listAssignableSalesStaff(actor.roles());
        return ResponseEntity.ok(ApiResponse.success("Assignable sales staff retrieved", response));
    }

    @GetMapping("/assignable-operators")
    @PreAuthorize("hasAuthority('OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<List<SalesStaffOptionResponse>>> listAssignableOperators(
            Authentication authentication) {
        BookingActor actor = actorResolver.resolve(authentication);
        List<SalesStaffOptionResponse> response = bookingService.listAssignableOperators(actor.roles());
        return ResponseEntity.ok(ApiResponse.success("Assignable operators retrieved", response));
    }

    @GetMapping("/transfer-history")
    @PreAuthorize("hasAuthority('BOOKING_MANAGE')")
    public ResponseEntity<ApiResponse<List<BookingTransferHistoryResponse>>> listTransferHistory(
            Authentication authentication) {
        BookingActor actor = actorResolver.resolve(authentication);
        List<BookingTransferHistoryResponse> response = bookingService.findTransferHistory(actor.roles());
        return ResponseEntity.ok(ApiResponse.success("Booking transfer history retrieved", response));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<BookingResponse>> findById(@PathVariable UUID id, Authentication authentication) {
        BookingActor actor = actorResolver.resolve(authentication);
        BookingResponse response = bookingService.findById(id, actor.profileId(), actor.roles());
        return ResponseEntity.ok(ApiResponse.success("Booking retrieved successfully", response));
    }

    @GetMapping("/{id}/history")
    public ResponseEntity<ApiResponse<List<BookingStatusHistoryResponse>>> findHistory(@PathVariable UUID id,
            Authentication authentication) {
        BookingActor actor = actorResolver.resolve(authentication);
        List<BookingStatusHistoryResponse> response = bookingService.findHistory(id, actor.profileId(), actor.roles());
        return ResponseEntity.ok(ApiResponse.success("Booking history retrieved successfully", response));
    }

    // Correction (2026-08-20): the SRS-audit comment previously here claimed no FE button calls
    // this directly — that's wrong. `claimBooking()` in bookingApi.js is called directly from
    // both BookingDetailPage.jsx and BookingQueuePage.jsx (Sales "nhận booking" action). This is
    // a live, user-facing use case, not internal-only — do not re-mark it legacy without
    // re-verifying against the FE call sites above.
    @PatchMapping("/{id}/claim")
    @PreAuthorize("hasAuthority('BOOKING_MANAGE')")
    public ResponseEntity<ApiResponse<BookingResponse>> claim(@PathVariable UUID id, Authentication authentication) {
        BookingActor actor = actorResolver.resolve(authentication);
        BookingResponse response = bookingService.claim(id, actor.profileId(), actor.accountId());
        return ResponseEntity.ok(ApiResponse.success("Booking claimed successfully", response));
    }

    @PatchMapping("/{id}/assign")
    @PreAuthorize("hasAuthority('BOOKING_MANAGE')")
    public ResponseEntity<ApiResponse<BookingResponse>> assign(@PathVariable UUID id,
            @Valid @RequestBody AssignBookingRequest req, Authentication authentication) {
        BookingActor actor = actorResolver.resolve(authentication);
        BookingResponse response = bookingService.assign(id, req.getSalesStaffProfileId(), actor.roles(),
                actor.accountId());
        return ResponseEntity.ok(ApiResponse.success("Booking assigned successfully", response));
    }

    /** ADR-ALT-ASSIGN: Manager chủ động chuyển booking sang Sale khác (override round-robin). */
    @PatchMapping("/{id}/reassign")
    @PreAuthorize("hasAuthority('BOOKING_MANAGE')")
    public ResponseEntity<ApiResponse<BookingResponse>> reassign(@PathVariable UUID id,
            @Valid @RequestBody ReassignBookingRequest req, Authentication authentication) {
        BookingActor actor = actorResolver.resolve(authentication);
        BookingResponse response = bookingService.reassign(id, req.getToSalesProfileId(),
                actor.accountId(), req.getReason(), actor.roles());
        return ResponseEntity.ok(ApiResponse.success("Booking reassigned successfully", response));
    }

    @PatchMapping("/{id}/decline")
    @PreAuthorize("hasAuthority('BOOKING_MANAGE')")
    public ResponseEntity<ApiResponse<BookingResponse>> decline(@PathVariable UUID id,
            @Valid @RequestBody DeclineBookingRequest req, Authentication authentication) {
        BookingActor actor = actorResolver.resolve(authentication);
        BookingResponse response = bookingService.decline(id, actor.profileId(), actor.accountId(), req.getReason());
        return ResponseEntity.ok(ApiResponse.success("Booking transferred to another sales staff", response));
    }

    /** Kênh OFFLINE — sale ghi nhận hộ việc trường từ chối đề xuất (ADR-ALT-02). */
    @PatchMapping("/{id}/record-rejection")
    @PreAuthorize("hasAuthority('BOOKING_MANAGE')")
    public ResponseEntity<ApiResponse<BookingResponse>> recordRejection(@PathVariable UUID id,
            @RequestBody RecordRejectionRequest req, Authentication authentication) {
        BookingActor actor = actorResolver.resolve(authentication);
        BookingResponse response = bookingService.recordRejection(id, req.reason(), actor.profileId(),
                actor.accountId());
        return ResponseEntity.ok(ApiResponse.success("School rejection recorded", response));
    }

    public record RecordRejectionRequest(String reason) {
    }

    @PatchMapping("/{id}/cancel")
    public ResponseEntity<ApiResponse<BookingResponse>> cancel(@PathVariable UUID id,
            @RequestBody(required = false) BookingCancellationRequest req, Authentication authentication) {
        BookingActor actor = actorResolver.resolve(authentication);
        String reason = req != null ? req.reason() : null;
        BookingResponse response = bookingService.cancel(id, reason,
                req != null ? req.requestedBy() : null,
                req != null ? req.requestChannel() : null,
                actor.roles(), actor.accountId());
        return ResponseEntity.ok(ApiResponse.success("Booking cancelled successfully", response));
    }

}
