package com.ventourkids.features.parent.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.parent.dto.ParentInvitationBatchResponse;
import com.ventourkids.features.parent.dto.ParentInvitationItemResult;
import com.ventourkids.features.parent.dto.ParentInvitationRequest;
import com.ventourkids.features.parent.service.ParentInvitationService;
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
 * REST endpoints for staff to manage parent invitations (Track A — Guardian).
 *
 * <p>All endpoints require an authenticated staff Bearer token; the service
 * performs role-level authorization per the invitation matrix (D2).</p>
 */
@Tag(name = "Parent Invitations", description = "Staff endpoints for inviting parents to track their children")
@RestController
@RequestMapping("/api/v1/operation-plans/{operationPlanId}/parent-invitations")
public class ParentInvitationController {

    private final ParentInvitationService parentInvitationService;

    public ParentInvitationController(ParentInvitationService parentInvitationService) {
        this.parentInvitationService = parentInvitationService;
    }

    /**
     * Invite parents for a batch of roster students on an operation plan.
     *
     * <p>POST /api/v1/operation-plans/{operationPlanId}/parent-invitations</p>
     *
     * @param operationPlanId the plan's UUID path variable
     * @param request         body containing rosterStudentIds
     * @param auth            authenticated actor (must be staff with invite authority)
     * @return batch response with per-student outcomes and aggregate summary
     */
    @Operation(summary = "Invite parents (Track A — Guardian)",
               description = "Sends SMS invitation links to parents of selected roster students.")
    @PostMapping
    public ApiResponse<ParentInvitationBatchResponse> invite(
            @PathVariable UUID operationPlanId,
            @RequestBody ParentInvitationRequest request,
            Authentication auth) {

        UUID actorId = extractActorId(auth);
        Set<String> authorities = extractAuthorities(auth);
        ParentInvitationBatchResponse response =
                parentInvitationService.invite(actorId, authorities, operationPlanId, request);
        return ApiResponse.success("Parent invitations processed", response);
    }

    /**
     * Resend invitations for pending (not yet activated) accounts.
     *
     * <p>POST /api/v1/operation-plans/{operationPlanId}/parent-invitations/resend</p>
     */
    @Operation(summary = "Resend parent invitations",
               description = "Resends SMS invitation links for students whose parents have not yet activated their accounts.")
    @PostMapping("/resend")
    public ApiResponse<ParentInvitationBatchResponse> resend(
            @PathVariable UUID operationPlanId,
            @RequestBody ParentInvitationRequest request,
            Authentication auth) {

        UUID actorId = extractActorId(auth);
        Set<String> authorities = extractAuthorities(auth);
        ParentInvitationBatchResponse response =
                parentInvitationService.resend(actorId, authorities, operationPlanId, request);
        return ApiResponse.success("Parent invitations resent", response);
    }

    /**
     * List invitation statuses for all students in the plan.
     *
     * <p>GET /api/v1/operation-plans/{operationPlanId}/parent-invitations</p>
     */
    @Operation(summary = "List parent invitation statuses",
               description = "Returns per-student invitation status for an operation plan.")
    @GetMapping
    public ApiResponse<List<ParentInvitationItemResult>> list(
            @PathVariable UUID operationPlanId,
            Authentication auth) {

        UUID actorId = extractActorId(auth);
        Set<String> authorities = extractAuthorities(auth);
        List<ParentInvitationItemResult> results =
                parentInvitationService.list(actorId, authorities, operationPlanId);
        return ApiResponse.success("Parent invitation statuses retrieved", results);
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private UUID extractActorId(Authentication auth) {
        if (auth == null || auth.getPrincipal() == null) {
            return null;
        }
        try {
            return UUID.fromString(auth.getPrincipal().toString());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private Set<String> extractAuthorities(Authentication auth) {
        if (auth == null) return Set.of();
        return auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());
    }
}
