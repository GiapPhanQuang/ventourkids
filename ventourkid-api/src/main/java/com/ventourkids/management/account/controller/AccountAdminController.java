package com.ventourkids.management.account.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.identity.dto.AccountResponse;
import com.ventourkids.features.identity.entity.AccountRole;
import com.ventourkids.features.identity.entity.AccountStatus;
import com.ventourkids.management.account.dto.AccountRoleChangeRequest;
import com.ventourkids.management.account.dto.AccountStatusChangeRequest;
import com.ventourkids.management.account.dto.CreateStaffAccountRequest;
import com.ventourkids.management.account.dto.StaffAccountResponse;
import com.ventourkids.management.account.service.AccountManagementService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/accounts")
@PreAuthorize("hasAuthority('ACCOUNT_MANAGE')")
public class AccountAdminController {
    private final AccountManagementService accountManagementService;

    public AccountAdminController(AccountManagementService accountManagementService) {
        this.accountManagementService = accountManagementService;
    }

    @GetMapping
    public ApiResponse<Page<AccountResponse>> listAccounts(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) AccountStatus status,
            @RequestParam(required = false) AccountRole role,
            Pageable pageable
    ) {
        Page<AccountResponse> page = accountManagementService.listAccounts(keyword, status, role, pageable);
        return ApiResponse.success("Accounts retrieved successfully", page);
    }

    @PostMapping("/staff")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<StaffAccountResponse> createStaffAccount(
            Authentication authentication,
            @Valid @RequestBody CreateStaffAccountRequest request
    ) {
        return ApiResponse.success(
                "Staff account created successfully",
                accountManagementService.createStaffAccount(actorId(authentication), request)
        );
    }

    @PostMapping("/{accountId}/lock")
    public ApiResponse<AccountResponse> lockAccount(
            Authentication authentication,
            @PathVariable UUID accountId,
            @Valid @RequestBody AccountStatusChangeRequest request
    ) {
        return ApiResponse.success(
                "Account locked successfully",
                accountManagementService.lockAccount(actorId(authentication), accountId, request.reason())
        );
    }

    @PostMapping("/{accountId}/unlock")
    public ApiResponse<AccountResponse> unlockAccount(
            Authentication authentication,
            @PathVariable UUID accountId,
            @Valid @RequestBody AccountStatusChangeRequest request
    ) {
        return ApiResponse.success(
                "Account unlocked successfully",
                accountManagementService.unlockAccount(actorId(authentication), accountId, request.reason())
        );
    }

    @PatchMapping("/{accountId}/role")
    public ApiResponse<AccountResponse> changeRole(
            Authentication authentication,
            @PathVariable UUID accountId,
            @Valid @RequestBody AccountRoleChangeRequest request
    ) {
        return ApiResponse.success(
                "Role changed successfully",
                accountManagementService.changeRole(actorId(authentication), accountId, request.role())
        );
    }

    private UUID actorId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}
