package com.ventourkids.features.booking.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.booking.dto.ExecuteTourCancellationRequest;
import com.ventourkids.features.booking.dto.RejectTourCancellationRequest;
import com.ventourkids.features.booking.dto.RequestTourCancellationRequest;
import com.ventourkids.features.booking.dto.TourCancellationQuoteResponse;
import com.ventourkids.features.booking.dto.TourCancellationResponse;
import com.ventourkids.features.booking.entity.TourCancellationGrounds;
import com.ventourkids.features.booking.service.TourCancellationService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class TourCancellationController {

    private final TourCancellationService tourCancellationService;
    private final BookingActorResolver actorResolver;

    public TourCancellationController(
            TourCancellationService tourCancellationService, BookingActorResolver actorResolver) {
        this.tourCancellationService = tourCancellationService;
        this.actorResolver = actorResolver;
    }

    @GetMapping("/bookings/{id}/tour-cancellation/quote")
    @PreAuthorize("hasAnyRole('TOUR_MANAGER', 'ADMIN', 'SALES_STAFF', 'SCHOOL_REPRESENTATIVE')")
    public ResponseEntity<ApiResponse<TourCancellationQuoteResponse>> quote(
            @PathVariable UUID id,
            @RequestParam(required = false, defaultValue = "SCHOOL") TourCancellationGrounds grounds,
            @RequestParam(required = false) BigDecimal amountPaid,
            @RequestParam(required = false) BigDecimal fixedFee,
            @RequestParam(required = false) BigDecimal nonRefundableCost) {
        TourCancellationQuoteResponse response = tourCancellationService.quote(
                id, grounds, amountPaid, fixedFee, nonRefundableCost);
        return ResponseEntity.ok(ApiResponse.success("Tour cancellation quote", response));
    }

    @GetMapping("/bookings/{id}/tour-cancellations")
    @PreAuthorize("hasAnyRole('TOUR_MANAGER', 'ADMIN', 'SALES_STAFF', 'SCHOOL_REPRESENTATIVE')")
    public ResponseEntity<ApiResponse<List<TourCancellationResponse>>> listForBooking(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success(
                "Tour cancellations retrieved", tourCancellationService.listForBooking(id)));
    }

    @GetMapping("/tour-cancellations/requests")
    @PreAuthorize("hasAnyRole('TOUR_MANAGER', 'ADMIN')")
    public ResponseEntity<ApiResponse<List<TourCancellationResponse>>> listOpenRequests() {
        return ResponseEntity.ok(ApiResponse.success(
                "Open tour-cancellation requests", tourCancellationService.listOpenRequests()));
    }

    @PostMapping("/bookings/{id}/tour-cancellation/request")
    @PreAuthorize("hasAnyRole('SCHOOL_REPRESENTATIVE', 'SALES_STAFF', 'TOUR_MANAGER', 'ADMIN')")
    public ResponseEntity<ApiResponse<TourCancellationResponse>> request(
            @PathVariable UUID id,
            @Valid @RequestBody RequestTourCancellationRequest req,
            Authentication authentication) {
        BookingActor actor = actorResolver.resolve(authentication);
        TourCancellationResponse response =
                tourCancellationService.request(id, req, actor.accountId(), actor.roles());
        return ResponseEntity.status(201).body(ApiResponse.success("Tour cancellation requested", response));
    }

    @PostMapping("/bookings/{id}/tour-cancellation/reject")
    @PreAuthorize("hasAnyRole('TOUR_MANAGER', 'ADMIN')")
    public ResponseEntity<ApiResponse<TourCancellationResponse>> reject(
            @PathVariable UUID id,
            @Valid @RequestBody RejectTourCancellationRequest req,
            Authentication authentication) {
        BookingActor actor = actorResolver.resolve(authentication);
        TourCancellationResponse response =
                tourCancellationService.reject(id, req, actor.accountId(), actor.roles());
        return ResponseEntity.ok(ApiResponse.success("Tour cancellation request rejected", response));
    }

    @PostMapping("/bookings/{id}/tour-cancellation")
    @PreAuthorize("hasAnyRole('TOUR_MANAGER', 'ADMIN')")
    public ResponseEntity<ApiResponse<TourCancellationResponse>> execute(
            @PathVariable UUID id,
            @Valid @RequestBody ExecuteTourCancellationRequest req,
            Authentication authentication) {
        BookingActor actor = actorResolver.resolve(authentication);
        TourCancellationResponse response =
                tourCancellationService.execute(id, req, actor.accountId(), actor.roles());
        return ResponseEntity.ok(ApiResponse.success("Tour cancelled", response));
    }
}
