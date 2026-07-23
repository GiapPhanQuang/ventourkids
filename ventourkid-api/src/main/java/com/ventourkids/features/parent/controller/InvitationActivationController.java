package com.ventourkids.features.parent.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.identity.dto.AuthTokensResponse;
import com.ventourkids.features.parent.dto.AcceptInvitationRequest;
import com.ventourkids.features.parent.dto.AcceptInvitationResponse;
import com.ventourkids.features.parent.dto.SetInvitationPasswordRequest;
import com.ventourkids.features.parent.service.InvitationActivationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public endpoints for activating a parent/teacher account via an invitation link.
 *
 * <p>Both endpoints are {@code permitAll} — authentication is handled via the
 * challenge JWT claim ({@code typ=INVITE_SET_PASSWORD}), not Bearer JWT.</p>
 *
 * <p>Flow:
 * <ol>
 *   <li>{@code POST /api/v1/auth/invitations/accept} — submit raw token → receive challenge JWT</li>
 *   <li>{@code POST /api/v1/auth/invitations/set-password} — submit challenge JWT + new password → receive auth session</li>
 * </ol>
 * </p>
 */
@Tag(name = "Invitation Activation", description = "Public endpoints for activating parent/teacher accounts via SMS invitation")
@RestController
@RequestMapping("/api/v1/auth/invitations")
public class InvitationActivationController {

    private final InvitationActivationService activationService;

    public InvitationActivationController(InvitationActivationService activationService) {
        this.activationService = activationService;
    }

    /**
     * Step 1 — Validate the raw invitation token and issue a 15-minute challenge JWT.
     *
     * <p>POST /api/v1/auth/invitations/accept</p>
     *
     * @param request contains the raw URL-safe token from the SMS deep link
     * @return challenge JWT + masked phone number
     */
    @Operation(summary = "Accept invitation token (step 1)",
               description = "Validates the raw invitation token from the SMS link. Returns a short-lived challenge JWT "
                       + "and the masked phone number for the set-password step.")
    @PostMapping("/accept")
    public ApiResponse<AcceptInvitationResponse> accept(
            @RequestBody AcceptInvitationRequest request) {
        AcceptInvitationResponse response = activationService.acceptInvitation(request);
        return ApiResponse.success("Invitation accepted — please set your password", response);
    }

    /**
     * Step 2 — Set password and activate the account, returning a full auth session.
     *
     * <p>POST /api/v1/auth/invitations/set-password</p>
     *
     * @param request  challenge JWT + new password + confirmation
     * @param servletRequest HTTP request (for device ID from header)
     * @return access + refresh tokens
     */
    @Operation(summary = "Set invitation password (step 2)",
               description = "Validates the challenge JWT and sets the account password. Returns a full Bearer auth session.")
    @PostMapping("/set-password")
    public ApiResponse<AuthTokensResponse> setPassword(
            @RequestBody SetInvitationPasswordRequest request,
            HttpServletRequest servletRequest) {

        String deviceId = servletRequest.getHeader("X-Device-Id");
        AuthTokensResponse response = activationService.setPassword(request, deviceId);
        return ApiResponse.success("Account activated successfully", response);
    }
}
