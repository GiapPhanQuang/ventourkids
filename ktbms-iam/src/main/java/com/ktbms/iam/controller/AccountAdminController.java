package com.ktbms.iam.controller;

import com.ktbms.iam.domain.entity.User;
import com.ktbms.iam.dto.request.AccountActionRequest;
import com.ktbms.iam.dto.response.AccountActionResponse;
import com.ktbms.iam.service.AccountAdminService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/**
 * Admin account management endpoints.
 * UC-AUTH-03: POST /api/v1/admin/accounts/{id}/lock
 * UC-AUTH-04: POST /api/v1/admin/accounts/{id}/unlock
 * All endpoints require ADMIN role (enforced by SecurityConfig + @PreAuthorize).
 */
@RestController
@RequestMapping("/api/v1/admin/accounts")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AccountAdminController {

    private final AccountAdminService adminService;

    /**
     * UC-AUTH-03: Lock a user account.
     * 200 OK with lock confirmation + revoked session count.
     */
    @PostMapping("/{targetUserId}/lock")
    public ResponseEntity<AccountActionResponse> lockAccount(
        @PathVariable java.util.UUID targetUserId,
        @RequestBody @Valid AccountActionRequest req,
        @RequestAttribute("_iam_user") User currentAdmin
    ) {
        AccountActionRequest resolvedReq = new AccountActionRequest(
            targetUserId, req.reason(), req.correlationId());
        return ResponseEntity.ok(adminService.lockAccount(currentAdmin.getId(), resolvedReq));
    }

    /**
     * UC-AUTH-04: Unlock a user account.
     * 200 OK with restored status.
     */
    @PostMapping("/{targetUserId}/unlock")
    public ResponseEntity<AccountActionResponse> unlockAccount(
        @PathVariable java.util.UUID targetUserId,
        @RequestBody @Valid AccountActionRequest req,
        @RequestAttribute("_iam_user") User currentAdmin
    ) {
        AccountActionRequest resolvedReq = new AccountActionRequest(
            targetUserId, req.reason(), req.correlationId());
        return ResponseEntity.ok(adminService.unlockAccount(currentAdmin.getId(), resolvedReq));
    }
}
