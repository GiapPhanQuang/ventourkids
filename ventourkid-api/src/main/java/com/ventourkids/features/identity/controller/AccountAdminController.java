package com.ventourkids.features.identity.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.identity.dto.AccountResponse;
import com.ventourkids.features.identity.dto.AccountStatusChangeRequest;
import com.ventourkids.features.identity.service.AccountManagementService;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/accounts")
public class AccountAdminController {
    private final AccountManagementService accountManagementService;

    public AccountAdminController(AccountManagementService accountManagementService) {
        this.accountManagementService = accountManagementService;
    }

    @PostMapping("/{accountId}/lock")
    public ApiResponse<AccountResponse> lockAccount(
            Authentication authentication,
            @PathVariable UUID accountId,
            @Valid @RequestBody AccountStatusChangeRequest request
    ) {
        if (true) throw new UnsupportedOperationException("Not implemented - Red Phase stub");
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
        if (true) throw new UnsupportedOperationException("Not implemented - Red Phase stub");
        return ApiResponse.success(
                "Account unlocked successfully",
                accountManagementService.unlockAccount(actorId(authentication), accountId, request.reason())
        );
    }

    private UUID actorId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}
