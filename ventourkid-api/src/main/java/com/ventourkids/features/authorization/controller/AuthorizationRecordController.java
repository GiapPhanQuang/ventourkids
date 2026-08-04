package com.ventourkids.features.authorization.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.authorization.dto.AuthorizationRecordResponse;
import com.ventourkids.features.authorization.dto.RecordAuthorizationsRequest;
import com.ventourkids.features.authorization.service.AuthorizationRecordService;
import com.ventourkids.features.booking.controller.BookingActorResolver;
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

import java.util.List;
import java.util.UUID;

/**
 * School-managed authorization records — FACE_ATTENDANCE opt-in per student × tour.
 * GPS / media / livestream are mandatory tour terms (not parental opt-in scopes).
 */
@RestController
@RequestMapping("/api/v1/operation-plans/{operationPlanId}/authorization-records")
public class AuthorizationRecordController {

    private final AuthorizationRecordService authorizationRecordService;
    private final BookingActorResolver bookingActorResolver;

    public AuthorizationRecordController(
            AuthorizationRecordService authorizationRecordService,
            BookingActorResolver bookingActorResolver) {
        this.authorizationRecordService = authorizationRecordService;
        this.bookingActorResolver = bookingActorResolver;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_VIEW', 'ROSTER_VIEW', 'BOOKING_VIEW') or hasRole('PARENT')")
    public ResponseEntity<ApiResponse<List<AuthorizationRecordResponse>>> list(
            @PathVariable UUID operationPlanId,
            @RequestParam(required = false) UUID rosterStudentId) {
        return ResponseEntity.ok(ApiResponse.success("Authorization records",
                authorizationRecordService.listActive(operationPlanId, rosterStudentId)));
    }

    /** Ops / TM / Sales — paper or phone-proxy FACE consent. */
    @PostMapping
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE', 'BOOKING_MANAGE')")
    public ResponseEntity<ApiResponse<List<AuthorizationRecordResponse>>> recordByStaff(
            @PathVariable UUID operationPlanId,
            @Valid @RequestBody RecordAuthorizationsRequest request,
            Authentication authentication) {
        UUID accountId = UUID.fromString(authentication.getName());
        return ResponseEntity.ok(ApiResponse.success("Authorization records saved",
                authorizationRecordService.recordByStaff(operationPlanId, accountId, request)));
    }

    /** School Rep (ONLINE booking only) — paper FACE consent collected at school. */
    @PostMapping("/school")
    @PreAuthorize("hasRole('SCHOOL_REPRESENTATIVE')")
    public ResponseEntity<ApiResponse<List<AuthorizationRecordResponse>>> recordBySchool(
            @PathVariable UUID operationPlanId,
            @Valid @RequestBody RecordAuthorizationsRequest request,
            Authentication authentication) {
        var actor = bookingActorResolver.resolve(authentication);
        return ResponseEntity.ok(ApiResponse.success("Authorization records saved",
                authorizationRecordService.recordBySchool(
                        operationPlanId, actor.accountId(), actor.profileId(), request)));
    }
}
