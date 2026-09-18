package com.ventourkids.features.authorization.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.authorization.dto.AuthorizationRecordResponse;
import com.ventourkids.features.authorization.dto.ConsentPackageRequest;
import com.ventourkids.features.authorization.dto.PublicConsentSubmitRequest;
import com.ventourkids.features.authorization.service.ParentConsentInvitationService;
import com.ventourkids.features.booking.controller.BookingActorResolver;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.core.Authentication;

@RestController
public class ParentConsentController {
    private final ParentConsentInvitationService service;
    private final BookingActorResolver bookingActorResolver;
    public ParentConsentController(ParentConsentInvitationService service, BookingActorResolver bookingActorResolver) {
        this.service = service; this.bookingActorResolver = bookingActorResolver;
    }

    @PostMapping("/api/v1/operation-plans/{planId}/consent-package/dispatch")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE','OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<Map<String,Object>>> dispatch(@PathVariable UUID planId,
            @Valid @RequestBody ConsentPackageRequest request) {
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(
                ApiResponse.success("Consent package queued for dispatch", service.createAndDispatch(planId, request)));
    }

    @GetMapping("/api/v1/operation-plans/{planId}/consent-statuses")
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_VIEW','OPERATIONPLAN_MANAGE','OPERATIONPLAN_APPROVE')")
    public ResponseEntity<ApiResponse<List<Map<String,Object>>>> statuses(@PathVariable UUID planId) {
        return ResponseEntity.ok(ApiResponse.success("Consent statuses", service.statuses(planId)));
    }

    @GetMapping("/api/v1/school/operation-plans/{planId}/consent-statuses")
    @PreAuthorize("hasRole('SCHOOL_REPRESENTATIVE')")
    public ResponseEntity<ApiResponse<List<Map<String,Object>>>> schoolStatuses(@PathVariable UUID planId,
            Authentication authentication) {
        UUID profileId = bookingActorResolver.resolve(authentication).profileId();
        return ResponseEntity.ok(ApiResponse.success("Consent statuses", service.statusesForSchool(planId, profileId)));
    }

    @GetMapping("/api/v1/public/consents/{token}")
    public ApiResponse<Map<String,Object>> open(@PathVariable String token) { return ApiResponse.success("Consent invitation", service.open(token)); }

    @PostMapping("/api/v1/public/consents/{token}/otp")
    public ApiResponse<Map<String,Object>> sendOtp(@PathVariable String token) { return ApiResponse.success("Consent OTP sent", service.sendOtp(token)); }

    @PostMapping("/api/v1/public/consents/{token}/submit")
    public ApiResponse<List<AuthorizationRecordResponse>> submit(@PathVariable String token,
            @Valid @RequestBody PublicConsentSubmitRequest request) {
        return ApiResponse.success("Consent choices recorded", service.submit(token, request));
    }
}
