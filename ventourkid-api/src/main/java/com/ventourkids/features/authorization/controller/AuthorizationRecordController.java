package com.ventourkids.features.authorization.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.authorization.dto.AuthorizationRecordResponse;
import com.ventourkids.features.authorization.dto.RecordAuthorizationsRequest;
import com.ventourkids.features.authorization.service.AuthorizationRecordService;
import com.ventourkids.features.booking.controller.BookingActor;
import com.ventourkids.features.booking.controller.BookingActorResolver;
import com.ventourkids.management.operationplan.controller.OperationPlanActor;
import com.ventourkids.management.operationplan.controller.OperationPlanActorResolver;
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
 * School-managed authorization records (BR-23/24/29) — 4 scopes per student × tour.
 */
@RestController
@RequestMapping("/api/v1/operation-plans/{operationPlanId}/authorization-records")
public class AuthorizationRecordController {

    private final AuthorizationRecordService authorizationRecordService;
    private final OperationPlanActorResolver operationPlanActorResolver;
    private final BookingActorResolver bookingActorResolver;

    public AuthorizationRecordController(
            AuthorizationRecordService authorizationRecordService,
            OperationPlanActorResolver operationPlanActorResolver,
            BookingActorResolver bookingActorResolver) {
        this.authorizationRecordService = authorizationRecordService;
        this.operationPlanActorResolver = operationPlanActorResolver;
        this.bookingActorResolver = bookingActorResolver;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_VIEW', 'ROSTER_VIEW', 'BOOKING_VIEW') or hasRole('SCHOOL_REPRESENTATIVE') or hasRole('PARENT')")
    public ResponseEntity<ApiResponse<List<AuthorizationRecordResponse>>> list(
            @PathVariable UUID operationPlanId,
            @RequestParam(required = false) UUID rosterStudentId) {
        return ResponseEntity.ok(ApiResponse.success("Authorization records",
                authorizationRecordService.listActive(operationPlanId, rosterStudentId)));
    }

    @PostMapping("/school")
    @PreAuthorize("hasRole('SCHOOL_REPRESENTATIVE')")
    public ResponseEntity<ApiResponse<List<AuthorizationRecordResponse>>> recordBySchool(
            @PathVariable UUID operationPlanId,
            @Valid @RequestBody RecordAuthorizationsRequest request,
            Authentication authentication) {
        BookingActor actor = bookingActorResolver.resolve(authentication);
        return ResponseEntity.ok(ApiResponse.success("Authorizations recorded",
                authorizationRecordService.recordBySchoolRep(
                        operationPlanId, actor.profileId(), actor.accountId(), request)));
    }

    @PostMapping
    @PreAuthorize("hasAnyAuthority('OPERATIONPLAN_MANAGE', 'OPERATIONPLAN_APPROVE', 'ROSTER_VIEW') or hasRole('SALES_STAFF')")
    public ResponseEntity<ApiResponse<List<AuthorizationRecordResponse>>> recordByStaff(
            @PathVariable UUID operationPlanId,
            @Valid @RequestBody RecordAuthorizationsRequest request,
            Authentication authentication) {
        OperationPlanActor actor = operationPlanActorResolver.resolve(authentication);
        // Sales may not resolve as op-plan actor — fall back to JWT subject.
        UUID accountId = actor.accountId() != null
                ? actor.accountId()
                : UUID.fromString(authentication.getName());
        return ResponseEntity.ok(ApiResponse.success("Authorizations recorded",
                authorizationRecordService.recordByStaff(operationPlanId, accountId, request)));
    }
}
