package com.ventourkids.features.contact.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.contact.dto.ContactSiteAdminResponse;
import com.ventourkids.features.contact.dto.UpdateContactSiteRequest;
import com.ventourkids.features.contact.service.ContactSiteConfigService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Admin Contact Site", description = "Admin management for public contact site configuration")
@RestController
@RequestMapping("/api/v1/admin/contact-site")
@RequiredArgsConstructor
public class AdminContactConfigController {

    private final ContactSiteConfigService contactSiteConfigService;

    @GetMapping
    @PreAuthorize("hasAuthority('SYSTEM_POLICY_MANAGE')")
    @Operation(summary = "Get contact site configuration (admin)")
    public ApiResponse<ContactSiteAdminResponse> getConfig() {
        return ApiResponse.success(
                "Contact site configuration retrieved",
                contactSiteConfigService.getAdminConfig());
    }

    @PutMapping
    @PreAuthorize("hasAuthority('SYSTEM_POLICY_MANAGE')")
    @Operation(summary = "Update contact site configuration")
    public ApiResponse<ContactSiteAdminResponse> updateConfig(
            Authentication authentication,
            @Valid @RequestBody UpdateContactSiteRequest request) {
        return ApiResponse.success(
                "Contact site configuration updated",
                contactSiteConfigService.updateConfig(actorId(authentication), request));
    }

    private UUID actorId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}
