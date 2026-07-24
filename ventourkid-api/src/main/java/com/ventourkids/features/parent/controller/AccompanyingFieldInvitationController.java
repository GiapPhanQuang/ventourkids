package com.ventourkids.features.parent.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.parent.dto.FieldInvitationBatchResponse;
import com.ventourkids.features.parent.dto.FieldInvitationItemResult;
import com.ventourkids.features.parent.dto.FieldInvitationRequest;
import com.ventourkids.features.parent.service.AccompanyingFieldInvitationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * REST endpoints for inviting field adults (TEACHER / ACCOMPANYING_PARENT) — Track B.
 */
@Tag(name = "Field Invitations", description = "Staff endpoints for inviting teachers and accompanying parents (Track B)")
@RestController
@RequestMapping("/api/v1/operation-plans/{operationPlanId}/field-invitations")
public class AccompanyingFieldInvitationController {

    private final AccompanyingFieldInvitationService fieldInvitationService;

    public AccompanyingFieldInvitationController(AccompanyingFieldInvitationService fieldInvitationService) {
        this.fieldInvitationService = fieldInvitationService;
    }

    @Operation(summary = "Invite field adults (Track B)",
               description = "Sends SMS invitations to teachers and accompanying parents; seeds trip_field_grants.")
    @PostMapping
    public ApiResponse<FieldInvitationBatchResponse> invite(
            @PathVariable UUID operationPlanId,
            @RequestBody FieldInvitationRequest request,
            Authentication auth) {
        UUID actorId = actorId(auth);
        Set<String> authorities = authorities(auth);
        FieldInvitationBatchResponse response =
                fieldInvitationService.invite(actorId, authorities, operationPlanId, request);
        return ApiResponse.success("Field invitations processed", response);
    }

    @Operation(summary = "Resend field adult invitations")
    @PostMapping("/resend")
    public ApiResponse<FieldInvitationBatchResponse> resend(
            @PathVariable UUID operationPlanId,
            @RequestBody FieldInvitationRequest request,
            Authentication auth) {
        UUID actorId = actorId(auth);
        Set<String> authorities = authorities(auth);
        FieldInvitationBatchResponse response =
                fieldInvitationService.resend(actorId, authorities, operationPlanId, request);
        return ApiResponse.success("Field invitations resent", response);
    }

    @Operation(summary = "List field invitation statuses")
    @GetMapping
    public ApiResponse<List<FieldInvitationItemResult>> list(
            @PathVariable UUID operationPlanId,
            Authentication auth) {
        UUID actorId = actorId(auth);
        Set<String> authorities = authorities(auth);
        List<FieldInvitationItemResult> results =
                fieldInvitationService.list(actorId, authorities, operationPlanId);
        return ApiResponse.success("Field invitation statuses retrieved", results);
    }

    private UUID actorId(Authentication auth) {
        if (auth == null || auth.getPrincipal() == null) return null;
        try { return UUID.fromString(auth.getPrincipal().toString()); }
        catch (IllegalArgumentException ex) { return null; }
    }

    private Set<String> authorities(Authentication auth) {
        if (auth == null) return Set.of();
        return auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());
    }
}
